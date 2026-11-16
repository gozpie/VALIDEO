import { fileURLToPath } from 'node:url';
import { expect, test } from '@playwright/test';
import { EMAIL, PASSWORD, createShot } from './helpers';

const SALLE = fileURLToPath(new URL('../../../tests/fixtures/splats/salle.ply', import.meta.url));

/** Décor 3D réel (Gaussian Splatting) importé dans l'éditeur, vu de la caméra, enregistré. */
test.describe('décor 3D', () => {
  test.skip(!EMAIL || !PASSWORD, 'E2E_EMAIL et E2E_PASSWORD requis (compte de test)');

  test('importer un décor .ply, le voir dans la vue caméra, enregistrer et recharger', async ({
    page,
  }) => {
    const errors: string[] = [];
    page.on('pageerror', (error) => errors.push(error.message));
    const shotId = await createShot(page);
    await page.goto(`/shots/${shotId}/editor`);
    await expect(page.locator('[data-testid="viewport"] canvas')).toBeVisible();

    const ajouter = page.getByRole('region', { name: 'Ajouter' });
    await ajouter.getByLabel('Fichier du décor 3D').setInputFiles(SALLE);
    await expect(page.getByText('Décor importé : 3 100 points')).toBeVisible({ timeout: 30_000 });
    const objets = page.getByRole('tree', { name: 'Objets' });
    await expect(objets.getByRole('treeitem', { name: 'Décor 3D - salle' })).toBeVisible();

    // Une caméra du plateau : la vue caméra montre le décor (des pixels non noirs).
    await ajouter.getByRole('button', { name: 'Plan moyen' }).click();
    const vue = page.getByTestId('camera-view').locator('canvas');
    await expect(vue).toBeVisible();
    await expect
      .poll(
        () =>
          vue.evaluate((canvas: HTMLCanvasElement) => {
            const copie = document.createElement('canvas');
            copie.width = 64;
            copie.height = 36;
            const ctx = copie.getContext('2d');
            if (!ctx) return 0;
            ctx.drawImage(canvas, 0, 0, 64, 36);
            const { data } = ctx.getImageData(0, 0, 64, 36);
            let clairs = 0;
            for (let i = 0; i < data.length; i += 4) if ((data[i] ?? 0) > 60) clairs += 1;
            return clairs;
          }),
        { timeout: 20_000 },
      )
      .toBeGreaterThan(200);

    await page.getByRole('button', { name: 'Enregistrer' }).click();
    await expect(page.getByRole('status')).toHaveText('Enregistré');
    await page.reload();
    await expect(
      page
        .getByRole('tree', { name: 'Objets' })
        .getByRole('treeitem', { name: 'Décor 3D - salle' }),
    ).toBeVisible();
    expect(errors).toEqual([]);
  });
});
