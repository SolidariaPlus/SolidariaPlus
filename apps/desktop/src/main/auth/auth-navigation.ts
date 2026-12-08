/** Rules of the sign-in window, apart from Electron so they can be tested. */

export function isRedirect(url: string, redirectUri: string): boolean {
  if (!URL.canParse(url)) return false;
  const actual = new URL(url);
  const expected = new URL(redirectUri);
  return actual.origin === expected.origin && actual.pathname === expected.pathname;
}

/** The window only shows pages of the authorization server. */
export function isAllowedNavigation(url: string, issuer: string): boolean {
  return URL.canParse(url) && new URL(url).origin === new URL(issuer).origin;
}
