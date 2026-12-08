export function requireEnv(name: string): string {
  const value = process.env[name];
  if (!value) throw new Error(`Missing environment variable ${name}`);
  return value;
}

/**
 * The Neon integration on Vercel was connected with the prefix "CPA_DATA_PROD_",
 * so it sets CPA_DATA_PROD_DATABASE_URL. DATABASE_URL (local, or set by hand) wins.
 */
export const DATABASE_URL_FALLBACKS = ["DATABASE_URL", "CPA_DATA_PROD_DATABASE_URL"] as const;

export function databaseUrl(env: NodeJS.ProcessEnv = process.env): string {
  for (const name of DATABASE_URL_FALLBACKS) {
    const value = env[name];
    if (value) return value;
  }
  throw new Error(`Missing environment variable ${DATABASE_URL_FALLBACKS.join(" or ")}`);
}
