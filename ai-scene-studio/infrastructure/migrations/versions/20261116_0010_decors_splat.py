"""Décors en Gaussian Splatting : assets de type « splat ».

Revision ID: 0010
Revises: 0009
Create Date: 2026-11-16 15:00:00.000000+00:00
"""

from collections.abc import Sequence

from alembic import op

revision: str = "0010"
down_revision: str | None = "0009"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None

OLD_TYPES = (
    "'model', 'texture', 'hdri', 'image', 'video', 'reference', 'render', 'render_pass', 'audio'"
)


def upgrade() -> None:
    op.drop_constraint(op.f("ck_assets_type_valid"), "assets", type_="check")
    op.create_check_constraint(
        op.f("ck_assets_type_valid"), "assets", f"type IN ({OLD_TYPES}, 'splat')"
    )


def downgrade() -> None:
    op.execute("DELETE FROM assets WHERE type = 'splat'")
    op.drop_constraint(op.f("ck_assets_type_valid"), "assets", type_="check")
    op.create_check_constraint(op.f("ck_assets_type_valid"), "assets", f"type IN ({OLD_TYPES})")
