import { expect, test } from "@playwright/test";

const email = process.env.E2E_EMAIL || "admin@portfolio.local";
const password = process.env.E2E_PASSWORD || "Admin123!";

test("login and open projects", async ({ page }) => {
  await page.goto("/login");
  await page.locator("#email").fill(email);
  await page.locator("#password").fill(password);
  await page.getByRole("button", { name: /продолжить|войти/i }).click();
  await expect(page).toHaveURL(/\/projects/);
  await expect(page.getByText(/проект/i).first()).toBeVisible({ timeout: 20_000 });
});
