"""Modèle de données de la phase 1 : identités, workspaces, projets, séquences et plans.

Conventions :
- identifiants UUID générés côté application (stables, jamais réutilisés) ;
- dates ``timestamptz`` en UTC, renseignées par PostgreSQL ;
- énumérations stockées en texte et contraintes par ``CHECK`` (évolution sans ``ALTER TYPE``) ;
- l'ordre des séquences et des plans est unique par parent, contrôlé en fin de transaction
  (``DEFERRABLE INITIALLY DEFERRED``) pour permettre les réordonnancements en une transaction.

Scènes (phase 2) : une scène par plan, des révisions immuables dont le snapshot JSON est stocké
en S3 (clé dérivée de son SHA-256). La révision active d'un plan (``active_scene_revision_id`` du
cahier des charges) est ``scenes.head_revision_id``.
"""

import uuid
from datetime import datetime
from typing import Any, Final

from sqlalchemy import (
    BigInteger,
    CheckConstraint,
    DateTime,
    Float,
    ForeignKey,
    Index,
    Integer,
    String,
    Text,
    UniqueConstraint,
    func,
    text,
)
from sqlalchemy.dialects.postgresql import JSONB, UUID
from sqlalchemy.orm import Mapped, mapped_column

from ass_api.db.base import Base

WORKSPACE_ROLES: Final = ("owner", "admin", "editor", "viewer")
# Le rôle owner ne s'obtient pas par invitation.
INVITABLE_ROLES: Final = ("admin", "editor", "viewer")
COLOR_SPACES: Final = ("srgb", "rec709", "acescg", "linear_rec709")
MAX_RESOLUTION: Final = 16384
JOB_STATUSES: Final = (
    "queued",
    "preparing",
    "running",
    "processing",
    "completed",
    "failed",
    "cancelled",
)
TERMINAL_JOB_STATUSES: Final = frozenset({"completed", "failed", "cancelled"})
# Studio de production (phase 6).
BIBLE_KINDS: Final = ("look", "character", "set", "prop")
SHOT_APPROACHES: Final = ("image_to_video", "multishot", "text_to_video", "still", "scene_3d")
SHOT_STATUSES: Final = ("todo", "in_progress", "review", "approved")
VERSION_KINDS: Final = ("image", "video")
ASSET_TYPES: Final = (
    "model",
    "texture",
    "hdri",
    "image",
    "video",
    "reference",
    "render",
    "render_pass",
    "audio",
    "splat",
)


def _in(column: str, values: tuple[str, ...]) -> str:
    quoted = ", ".join(f"'{value}'" for value in values)
    return f"{column} IN ({quoted})"


def _uuid_pk() -> Mapped[uuid.UUID]:
    return mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)


def _created_at() -> Mapped[datetime]:
    return mapped_column(DateTime(timezone=True), server_default=func.now(), nullable=False)


def _updated_at() -> Mapped[datetime]:
    return mapped_column(
        DateTime(timezone=True), server_default=func.now(), onupdate=func.now(), nullable=False
    )


class User(Base):
    __tablename__ = "users"
    __table_args__ = (
        # L'application normalise l'adresse en minuscules ; la base le garantit.
        CheckConstraint("email = lower(email)", name="email_lowercase"),
        CheckConstraint("length(display_name) > 0", name="display_name_not_empty"),
    )

    id: Mapped[uuid.UUID] = _uuid_pk()
    email: Mapped[str] = mapped_column(String(320), unique=True, nullable=False)
    # NULL : compte sans mot de passe local (invitation non acceptée ou identité externe).
    password_hash: Mapped[str | None] = mapped_column(Text, nullable=True)
    display_name: Mapped[str] = mapped_column(String(120), nullable=False)
    created_at: Mapped[datetime] = _created_at()
    updated_at: Mapped[datetime] = _updated_at()


class UserSession(Base):
    """Session de connexion. Seule l'empreinte SHA-256 du jeton du cookie est conservée."""

    __tablename__ = "user_sessions"

    id: Mapped[uuid.UUID] = _uuid_pk()
    token_hash: Mapped[str] = mapped_column(String(64), unique=True, nullable=False)
    user_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True
    )
    # Jeton anti-CSRF renvoyé au client, à présenter dans l'en-tête X-CSRF-Token.
    csrf_token: Mapped[str] = mapped_column(String(64), nullable=False)
    created_at: Mapped[datetime] = _created_at()
    expires_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), nullable=False, index=True
    )


class Workspace(Base):
    __tablename__ = "workspaces"
    __table_args__ = (CheckConstraint("length(name) > 0", name="name_not_empty"),)

    id: Mapped[uuid.UUID] = _uuid_pk()
    name: Mapped[str] = mapped_column(String(120), nullable=False)
    # Un utilisateur propriétaire ne peut pas être supprimé tant qu'il possède un workspace.
    owner_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("users.id", ondelete="RESTRICT"), nullable=False, index=True
    )
    created_at: Mapped[datetime] = _created_at()
    updated_at: Mapped[datetime] = _updated_at()


class WorkspaceMember(Base):
    __tablename__ = "workspace_members"
    __table_args__ = (CheckConstraint(_in("role", WORKSPACE_ROLES), name="role_valid"),)

    workspace_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("workspaces.id", ondelete="CASCADE"), primary_key=True
    )
    user_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("users.id", ondelete="CASCADE"), primary_key=True, index=True
    )
    role: Mapped[str] = mapped_column(String(16), nullable=False)
    created_at: Mapped[datetime] = _created_at()


class WorkspaceInvitation(Base):
    """Invitation à usage unique : seule l'empreinte SHA-256 du jeton du lien est conservée."""

    __tablename__ = "workspace_invitations"
    __table_args__ = (
        CheckConstraint("email = lower(email)", name="email_lowercase"),
        CheckConstraint(_in("role", INVITABLE_ROLES), name="role_valid"),
        # Une seule invitation en attente par adresse et par workspace.
        Index(
            "uq_workspace_invitations_pending_email",
            "workspace_id",
            "email",
            unique=True,
            postgresql_where=text("accepted_at IS NULL"),
        ),
    )

    id: Mapped[uuid.UUID] = _uuid_pk()
    workspace_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("workspaces.id", ondelete="CASCADE"), nullable=False
    )
    email: Mapped[str] = mapped_column(String(320), nullable=False)
    role: Mapped[str] = mapped_column(String(16), nullable=False)
    token_hash: Mapped[str] = mapped_column(String(64), unique=True, nullable=False)
    invited_by_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("users.id", ondelete="SET NULL"), nullable=True
    )
    created_at: Mapped[datetime] = _created_at()
    expires_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)
    accepted_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)


class Project(Base):
    __tablename__ = "projects"
    __table_args__ = (
        CheckConstraint("length(name) > 0", name="name_not_empty"),
        CheckConstraint("fps_numerator > 0 AND fps_denominator > 0", name="fps_positive"),
        CheckConstraint(
            f"resolution_width BETWEEN 1 AND {MAX_RESOLUTION} "
            f"AND resolution_height BETWEEN 1 AND {MAX_RESOLUTION}",
            name="resolution_range",
        ),
        CheckConstraint(_in("color_space", COLOR_SPACES), name="color_space_valid"),
    )

    id: Mapped[uuid.UUID] = _uuid_pk()
    workspace_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("workspaces.id", ondelete="CASCADE"), nullable=False, index=True
    )
    name: Mapped[str] = mapped_column(String(200), nullable=False)
    description: Mapped[str] = mapped_column(Text, nullable=False, server_default="")
    # fps rationnel (ex. 24000/1001) : aucune dérive flottante dans le calcul des frames.
    fps_numerator: Mapped[int] = mapped_column(Integer, nullable=False)
    fps_denominator: Mapped[int] = mapped_column(Integer, nullable=False, server_default="1")
    resolution_width: Mapped[int] = mapped_column(Integer, nullable=False)
    resolution_height: Mapped[int] = mapped_column(Integer, nullable=False)
    color_space: Mapped[str] = mapped_column(String(32), nullable=False, server_default="srgb")
    created_at: Mapped[datetime] = _created_at()
    updated_at: Mapped[datetime] = _updated_at()


class Sequence(Base):
    __tablename__ = "sequences"
    __table_args__ = (
        CheckConstraint("length(name) > 0", name="name_not_empty"),
        CheckConstraint("order_index >= 0", name="order_index_positive"),
        UniqueConstraint(
            "project_id",
            "order_index",
            name="uq_sequences_project_id_order_index",
            deferrable=True,
            initially="DEFERRED",
        ),
    )

    id: Mapped[uuid.UUID] = _uuid_pk()
    project_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("projects.id", ondelete="CASCADE"), nullable=False
    )
    name: Mapped[str] = mapped_column(String(200), nullable=False)
    order_index: Mapped[int] = mapped_column(Integer, nullable=False)
    created_at: Mapped[datetime] = _created_at()
    updated_at: Mapped[datetime] = _updated_at()


class Shot(Base):
    __tablename__ = "shots"
    __table_args__ = (
        CheckConstraint("length(name) > 0", name="name_not_empty"),
        CheckConstraint("order_index >= 0", name="order_index_positive"),
        CheckConstraint("duration_frames > 0", name="duration_positive"),
        CheckConstraint(_in("approach", SHOT_APPROACHES), name="approach_valid"),
        CheckConstraint(_in("status", SHOT_STATUSES), name="status_valid"),
        # fps propre au plan, ou hérité du projet (les deux colonnes NULL). Les IS NOT NULL sont
        # nécessaires : un CHECK évalué à NULL (une seule colonne renseignée) serait accepté.
        CheckConstraint(
            "(fps_numerator IS NULL AND fps_denominator IS NULL) "
            "OR (fps_numerator IS NOT NULL AND fps_denominator IS NOT NULL "
            "AND fps_numerator > 0 AND fps_denominator > 0)",
            name="fps_override_valid",
        ),
        UniqueConstraint(
            "sequence_id",
            "order_index",
            name="uq_shots_sequence_id_order_index",
            deferrable=True,
            initially="DEFERRED",
        ),
    )

    id: Mapped[uuid.UUID] = _uuid_pk()
    sequence_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("sequences.id", ondelete="CASCADE"), nullable=False
    )
    name: Mapped[str] = mapped_column(String(200), nullable=False)
    order_index: Mapped[int] = mapped_column(Integer, nullable=False)
    duration_frames: Mapped[int] = mapped_column(Integer, nullable=False)
    fps_numerator: Mapped[int | None] = mapped_column(Integer, nullable=True)
    fps_denominator: Mapped[int | None] = mapped_column(Integer, nullable=True)
    # Découpage (phase 6) : description professionnelle du plan et choix de fabrication.
    description: Mapped[str] = mapped_column(Text, nullable=False, server_default="")
    intention: Mapped[str] = mapped_column(Text, nullable=False, server_default="")
    dialogue: Mapped[str] = mapped_column(Text, nullable=False, server_default="")
    shot_size: Mapped[str] = mapped_column(String(80), nullable=False, server_default="")
    camera: Mapped[str] = mapped_column(Text, nullable=False, server_default="")
    approach: Mapped[str] = mapped_column(
        String(20), nullable=False, server_default="image_to_video"
    )
    status: Mapped[str] = mapped_column(String(16), nullable=False, server_default="todo")
    image_prompt: Mapped[str] = mapped_column(Text, nullable=False, server_default="")
    video_prompt: Mapped[str] = mapped_column(Text, nullable=False, server_default="")
    negative_prompt: Mapped[str] = mapped_column(Text, nullable=False, server_default="")
    # Version retenue du plan (image ou vidéo) ; NULL tant que rien n'est choisi.
    selected_version_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("shot_versions.id", ondelete="SET NULL", use_alter=True), nullable=True
    )
    created_at: Mapped[datetime] = _created_at()
    updated_at: Mapped[datetime] = _updated_at()


class ProjectScript(Base):
    """Version immuable du brief ou du script d'un projet (numérotée 1, 2, 3…)."""

    __tablename__ = "project_scripts"
    __table_args__ = (
        CheckConstraint("version >= 1", name="version_positive"),
        CheckConstraint("length(content) <= 500000", name="content_length"),
        UniqueConstraint("project_id", "version", name="uq_project_scripts_project_id_version"),
    )

    id: Mapped[uuid.UUID] = _uuid_pk()
    project_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("projects.id", ondelete="CASCADE"), nullable=False
    )
    version: Mapped[int] = mapped_column(Integer, nullable=False)
    title: Mapped[str] = mapped_column(String(200), nullable=False, server_default="")
    content: Mapped[str] = mapped_column(Text, nullable=False)
    created_by_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("users.id", ondelete="SET NULL"), nullable=True
    )
    created_at: Mapped[datetime] = _created_at()


class ProjectEdit(Base):
    """Montage du film (document du moteur de montage) ; une seule version vivante par projet."""

    __tablename__ = "project_edits"
    __table_args__ = (CheckConstraint("revision >= 1", name="revision_positive"),)

    project_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("projects.id", ondelete="CASCADE"), primary_key=True
    )
    document: Mapped[dict[str, Any]] = mapped_column(JSONB, nullable=False)
    # Lien entre le montage et le studio : médias → assets, plans → dernier asset monté.
    links: Mapped[dict[str, Any]] = mapped_column(JSONB, nullable=False, server_default="{}")
    revision: Mapped[int] = mapped_column(Integer, nullable=False, server_default="1")
    updated_by_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("users.id", ondelete="SET NULL"), nullable=True
    )
    updated_at: Mapped[datetime] = _updated_at()


class BibleEntry(Base):
    """Bible du projet : LOOK, personnages, décors, accessoires, avec image clé et galerie."""

    __tablename__ = "bible_entries"
    __table_args__ = (
        CheckConstraint(_in("kind", BIBLE_KINDS), name="kind_valid"),
        CheckConstraint("length(name) > 0", name="name_not_empty"),
        UniqueConstraint("project_id", "kind", "name", name="uq_bible_entries_project_kind_name"),
    )

    id: Mapped[uuid.UUID] = _uuid_pk()
    project_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("projects.id", ondelete="CASCADE"), nullable=False, index=True
    )
    kind: Mapped[str] = mapped_column(String(16), nullable=False)
    name: Mapped[str] = mapped_column(String(200), nullable=False)
    description: Mapped[str] = mapped_column(Text, nullable=False, server_default="")
    # Description visuelle en anglais, réutilisée telle quelle dans les prompts.
    prompt: Mapped[str] = mapped_column(Text, nullable=False, server_default="")
    key_asset_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("assets.id", ondelete="SET NULL"), nullable=True
    )
    # Images candidates (identifiants d'assets du workspace), la plus récente en dernier.
    image_asset_ids: Mapped[list[str]] = mapped_column(
        JSONB, nullable=False, server_default=text("'[]'::jsonb")
    )
    order_index: Mapped[int] = mapped_column(Integer, nullable=False, server_default="0")
    created_at: Mapped[datetime] = _created_at()
    updated_at: Mapped[datetime] = _updated_at()


class ShotBibleLink(Base):
    """Éléments de la bible présents dans un plan (personnages, décor, accessoires)."""

    __tablename__ = "shot_bible_links"

    shot_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("shots.id", ondelete="CASCADE"), primary_key=True
    )
    entry_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("bible_entries.id", ondelete="CASCADE"), primary_key=True, index=True
    )


class ShotVersion(Base):
    """Version d'un plan (image ou vidéo) ; `parent_id` forme l'arbre des allers-retours."""

    __tablename__ = "shot_versions"
    __table_args__ = (
        CheckConstraint(_in("kind", VERSION_KINDS), name="kind_valid"),
        CheckConstraint("number >= 1", name="number_positive"),
        UniqueConstraint("shot_id", "number", name="uq_shot_versions_shot_id_number"),
    )

    id: Mapped[uuid.UUID] = _uuid_pk()
    shot_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("shots.id", ondelete="CASCADE"), nullable=False
    )
    parent_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("shot_versions.id", ondelete="SET NULL"), nullable=True
    )
    number: Mapped[int] = mapped_column(Integer, nullable=False)
    kind: Mapped[str] = mapped_column(String(8), nullable=False)
    asset_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("assets.id", ondelete="CASCADE"), nullable=False
    )
    generation_job_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("generation_jobs.id", ondelete="SET NULL"), nullable=True
    )
    prompt: Mapped[str] = mapped_column(Text, nullable=False, server_default="")
    note: Mapped[str] = mapped_column(Text, nullable=False, server_default="")
    created_by_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("users.id", ondelete="SET NULL"), nullable=True
    )
    created_at: Mapped[datetime] = _created_at()


class Scene(Base):
    """Scène d'un plan. Son identifiant est le ``sceneId`` du document canonique."""

    __tablename__ = "scenes"
    __table_args__ = (CheckConstraint("schema_version >= 1", name="schema_version_positive"),)

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True)
    shot_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("shots.id", ondelete="CASCADE"), unique=True, nullable=False
    )
    schema_version: Mapped[int] = mapped_column(Integer, nullable=False)
    # Référence circulaire (révision → scène) : contrainte créée après les deux tables.
    head_revision_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("scene_revisions.id", ondelete="SET NULL", use_alter=True), nullable=True
    )
    created_at: Mapped[datetime] = _created_at()
    updated_at: Mapped[datetime] = _updated_at()


class SceneRevision(Base):
    """Révision immuable : jamais modifiée après création (seule la cascade l'efface)."""

    __tablename__ = "scene_revisions"
    __table_args__ = (
        CheckConstraint("length(snapshot_hash) = 64", name="snapshot_hash_sha256"),
        CheckConstraint("size_bytes > 0", name="size_positive"),
        Index("ix_scene_revisions_scene_id_created_at", "scene_id", "created_at"),
    )

    id: Mapped[uuid.UUID] = _uuid_pk()
    scene_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("scenes.id", ondelete="CASCADE"), nullable=False
    )
    parent_revision_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("scene_revisions.id", ondelete="SET NULL"), nullable=True
    )
    schema_version: Mapped[int] = mapped_column(Integer, nullable=False)
    snapshot_key: Mapped[str] = mapped_column(String(300), nullable=False)
    snapshot_hash: Mapped[str] = mapped_column(String(64), nullable=False)
    size_bytes: Mapped[int] = mapped_column(Integer, nullable=False)
    message: Mapped[str] = mapped_column(String(500), nullable=False, server_default="")
    created_by_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("users.id", ondelete="SET NULL"), nullable=True
    )
    created_at: Mapped[datetime] = _created_at()


class Asset(Base):
    """Fichier d'un workspace, référencé par son ID (jamais par son nom) depuis les scènes."""

    __tablename__ = "assets"
    __table_args__ = (
        CheckConstraint(_in("type", ASSET_TYPES), name="type_valid"),
        CheckConstraint("length(sha256) = 64", name="sha256_hex"),
        CheckConstraint("size_bytes > 0", name="size_positive"),
        CheckConstraint("length(name) > 0", name="name_not_empty"),
        # Un même contenu n'est stocké qu'une fois par workspace.
        UniqueConstraint("workspace_id", "sha256", name="uq_assets_workspace_id_sha256"),
        Index("ix_assets_workspace_id_created_at", "workspace_id", "created_at"),
    )

    id: Mapped[uuid.UUID] = _uuid_pk()
    workspace_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("workspaces.id", ondelete="CASCADE"), nullable=False
    )
    name: Mapped[str] = mapped_column(String(200), nullable=False)
    type: Mapped[str] = mapped_column(String(16), nullable=False)
    mime_type: Mapped[str] = mapped_column(String(100), nullable=False)
    storage_key: Mapped[str] = mapped_column(String(300), nullable=False)
    sha256: Mapped[str] = mapped_column(String(64), nullable=False)
    size_bytes: Mapped[int] = mapped_column(BigInteger, nullable=False)
    metadata_: Mapped[dict[str, Any]] = mapped_column(
        "metadata", JSONB, nullable=False, server_default=text("'{}'::jsonb")
    )
    created_by_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("users.id", ondelete="SET NULL"), nullable=True
    )
    created_at: Mapped[datetime] = _created_at()


class RenderJob(Base):
    """Rendu hors navigateur d'une révision de scène (Blender) : file Redis, état en base."""

    __tablename__ = "render_jobs"
    __table_args__ = (
        CheckConstraint(_in("status", JOB_STATUSES), name="status_valid"),
        CheckConstraint("progress >= 0 AND progress <= 1", name="progress_range"),
        UniqueConstraint(
            "workspace_id", "idempotency_key", name="uq_render_jobs_workspace_id_idempotency_key"
        ),
        Index("ix_render_jobs_shot_id_created_at", "shot_id", "created_at"),
        Index("ix_render_jobs_status", "status"),
    )

    id: Mapped[uuid.UUID] = _uuid_pk()
    workspace_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("workspaces.id", ondelete="CASCADE"), nullable=False
    )
    shot_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("shots.id", ondelete="CASCADE"), nullable=False
    )
    scene_revision_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("scene_revisions.id", ondelete="CASCADE"), nullable=False
    )
    status: Mapped[str] = mapped_column(String(16), nullable=False, server_default="queued")
    # Réglages validés : frames, résolution, échantillons, passes (voir routes/renders.py).
    settings: Mapped[dict[str, Any]] = mapped_column(JSONB, nullable=False)
    progress: Mapped[float] = mapped_column(Float, nullable=False, server_default="0")
    message: Mapped[str] = mapped_column(String(500), nullable=False, server_default="")
    error: Mapped[str | None] = mapped_column(Text, nullable=True)
    outputs: Mapped[dict[str, Any]] = mapped_column(
        JSONB, nullable=False, server_default=text("'{}'::jsonb")
    )
    idempotency_key: Mapped[str | None] = mapped_column(String(100), nullable=True)
    cancel_requested: Mapped[bool] = mapped_column(nullable=False, server_default=text("false"))
    worker_id: Mapped[str | None] = mapped_column(String(100), nullable=True)
    created_by_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("users.id", ondelete="SET NULL"), nullable=True
    )
    created_at: Mapped[datetime] = _created_at()
    started_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    heartbeat_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    completed_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)


class GenerationJob(Base):
    """Génération IA (texte, image ou vidéo) liée à une révision de scène immuable."""

    __tablename__ = "generation_jobs"
    __table_args__ = (
        CheckConstraint(_in("status", JOB_STATUSES), name="status_valid"),
        CheckConstraint("progress >= 0 AND progress <= 1", name="progress_range"),
        UniqueConstraint(
            "workspace_id",
            "idempotency_key",
            name="uq_generation_jobs_workspace_id_idempotency_key",
        ),
        Index("ix_generation_jobs_shot_id_created_at", "shot_id", "created_at"),
        Index("ix_generation_jobs_project_id_created_at", "project_id", "created_at"),
        Index("ix_generation_jobs_status_provider", "status", "provider"),
    )

    id: Mapped[uuid.UUID] = _uuid_pk()
    workspace_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("workspaces.id", ondelete="CASCADE"), nullable=False
    )
    project_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("projects.id", ondelete="CASCADE"), nullable=False
    )
    # Plan concerné ; NULL pour une génération du studio (découpage, bible, image de la bible).
    shot_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("shots.id", ondelete="CASCADE"), nullable=True
    )
    # Révision de scène ; NULL quand la scène 3D ne conditionne pas la génération.
    scene_revision_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("scene_revisions.id", ondelete="CASCADE"), nullable=True
    )
    # Rendu de préparation (image de la caméra, profondeur, normales) quand la scène conditionne.
    render_job_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("render_jobs.id", ondelete="SET NULL"), nullable=True
    )
    provider: Mapped[str] = mapped_column(String(50), nullable=False)
    model_id: Mapped[str] = mapped_column(String(100), nullable=False)
    model_version: Mapped[str | None] = mapped_column(String(100), nullable=True)
    mode: Mapped[str] = mapped_column(String(40), nullable=False)
    status: Mapped[str] = mapped_column(String(16), nullable=False, server_default="queued")
    request: Mapped[dict[str, Any]] = mapped_column(JSONB, nullable=False)
    progress: Mapped[float] = mapped_column(Float, nullable=False, server_default="0")
    message: Mapped[str] = mapped_column(String(500), nullable=False, server_default="")
    input_manifest_key: Mapped[str | None] = mapped_column(String(300), nullable=True)
    output_manifest_key: Mapped[str | None] = mapped_column(String(300), nullable=True)
    outputs: Mapped[dict[str, Any]] = mapped_column(
        JSONB, nullable=False, server_default=text("'{}'::jsonb")
    )
    external_id: Mapped[str | None] = mapped_column(String(200), nullable=True)
    estimated_cost: Mapped[float | None] = mapped_column(Float, nullable=True)
    actual_cost: Mapped[float | None] = mapped_column(Float, nullable=True)
    cost_unit: Mapped[str] = mapped_column(String(40), nullable=False, server_default="")
    error_details: Mapped[str | None] = mapped_column(Text, nullable=True)
    idempotency_key: Mapped[str | None] = mapped_column(String(100), nullable=True)
    cancel_requested: Mapped[bool] = mapped_column(nullable=False, server_default=text("false"))
    worker_id: Mapped[str | None] = mapped_column(String(100), nullable=True)
    created_by_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("users.id", ondelete="SET NULL"), nullable=True
    )
    created_at: Mapped[datetime] = _created_at()
    started_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    heartbeat_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    completed_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
