const AUTH_ORIGIN = "https://acely.invalid";
const invalidPathCharacter = /[\\\u0000-\u001f\u007f]/;

export function safeNext(value: string | null): string | null {
  if (!value?.startsWith("/") || value.startsWith("//") || invalidPathCharacter.test(value)) return null;

  try {
    const url = new URL(value, AUTH_ORIGIN);
    const path = decodeURIComponent(url.pathname);
    if (url.origin !== AUTH_ORIGIN || path.startsWith("//") || invalidPathCharacter.test(path)) return null;
    return url.pathname + url.search + url.hash;
  } catch {
    return null;
  }
}

export function authHref(path: string, next: string | null, email?: string): string {
  const params = new URLSearchParams();
  if (email) params.set("email", email);
  const destination = safeNext(next);
  if (destination) params.set("next", destination);
  return params.size ? path + "?" + params.toString() : path;
}
