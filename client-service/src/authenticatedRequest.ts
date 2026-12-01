import { getApiErrorMessage } from './apiErrorMessage.ts';

export class ApiRequestError extends Error {
  status: number;
  code?: string;
  constructor(status: number, message: string, code?: string) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

export class SessionExpiredError extends Error {
  constructor() {
    super('세션이 만료되었습니다. 다시 로그인해주세요.');
  }
}

export class ActiveTokenExpiredError extends Error {
  constructor() {
    super('좌석 선택 시간이 초과되었습니다. 예매를 다시 시작해주세요.');
  }
}

type Tokens = { accessToken: string; refreshToken: string };
export const SESSION_EXPIRED_EVENT = 'ticksy:session-expired';
export const LOGIN_SESSION_STORAGE_KEY = 'ticksy.loginSessionId';

export type AuthenticationStorage = Pick<Storage, 'getItem' | 'setItem' | 'removeItem'>;
export type TokenRefreshState = { pending?: { token: string; promise: Promise<void> } };

export function clearAuthenticationStorage(storage: AuthenticationStorage) {
  storage.removeItem('ticksy.accessToken');
  storage.removeItem('ticksy.refreshToken');
  storage.removeItem('ticksy.userName');
}

type Dependencies = {
  storage: AuthenticationStorage;
  fetch: typeof fetch;
  refreshState?: () => TokenRefreshState;
  onSessionExpired?: (message: string) => void;
};

async function isAuthenticationFailure(response: Response) {
  if (response.status !== 403) return false;

  try {
    const body = await response.clone().json() as { code?: string; error?: string };
    return ['TOKEN_EXPIRED', 'INVALID_TOKEN', 'UNAUTHORIZED', 'REFRESH_TOKEN_INVALID', 'REFRESH_TOKEN_MISMATCH']
      .includes(body?.code || '')
      || ['Access Token Expired', 'Access Token Required', 'Invalid or Tampered Token', 'Token Revoked']
        .includes(body?.error || '');
  } catch {
    return false;
  }
}

export function createAuthenticatedRequest(deps: Dependencies) {
  const localRefreshState: TokenRefreshState = {};
  let expirationNotified = false;

  function expireLogin(): never {
    // 예매 active-token은 로그인 토큰과 수명이 다르므로 유지한다.
    clearAuthenticationStorage(deps.storage);

    const error = new SessionExpiredError();
    if (!expirationNotified) {
      expirationNotified = true;
      deps.onSessionExpired?.(error.message);
    }

    throw error;
  }

  async function fetchResponse(url: string, options: RequestInit) {
    try {
      return await deps.fetch(url, options);
    } catch (error) {
      if (error instanceof DOMException && error.name === 'AbortError') throw error;
      throw new ApiRequestError(0, '서버에 연결하지 못했습니다. 연결 상태를 확인한 후 다시 시도해주세요.');
    }
  }

  async function responseError(response: Response): Promise<never> {
    const text = await response.text();
    let code: string | undefined;
    try {
      const body: unknown = JSON.parse(text);
      if (body && typeof body === 'object' && 'code' in body && typeof body.code === 'string') code = body.code;
    } catch { /* 일반 텍스트 응답 */ }
    if (code === 'ACTIVE_TOKEN_EXPIRED') throw new ActiveTokenExpiredError();
    throw new ApiRequestError(response.status, getApiErrorMessage(response.status, text), code);
  }

  async function refresh(refreshToken: string) {
    const response = await fetchResponse('/auth/api/v1/reissue', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Authorization-Refresh': `Bearer ${refreshToken}` },
    });
    if (response.status === 401 || response.status === 403) {
      if (deps.storage.getItem('ticksy.refreshToken') === refreshToken) clearAuthenticationStorage(deps.storage);
      return;
    }
    if (!response.ok) return responseError(response);
    const tokens = await response.json() as Tokens;
    if (!tokens.accessToken || !tokens.refreshToken) {
      throw new ApiRequestError(502, '로그인 정보를 갱신하지 못했습니다. 잠시 후 다시 시도해주세요.');
    }
    if (deps.storage.getItem('ticksy.refreshToken') === refreshToken) {
      deps.storage.setItem('ticksy.accessToken', tokens.accessToken);
      deps.storage.setItem('ticksy.refreshToken', tokens.refreshToken);
    }
  }

  async function refreshOnce() {
    const refreshToken = deps.storage.getItem('ticksy.refreshToken');
    if (!refreshToken) expireLogin();

    const state = deps.refreshState?.() ?? localRefreshState;
    if (state.pending?.token !== refreshToken) {
      const promise = refresh(refreshToken).finally(() => {
        if (state.pending?.promise === promise) delete state.pending;
      });
      state.pending = { token: refreshToken, promise };
    }
    await state.pending.promise;
    if (!deps.storage.getItem('ticksy.accessToken')) expireLogin();
  }

  function checkLoginSession(loginSession: string | null) {
    if (loginSession && deps.storage.getItem(LOGIN_SESSION_STORAGE_KEY) !== loginSession) {
      throw new ApiRequestError(409, '로그인 상태가 변경되었습니다. 다시 시도해주세요.');
    }
  }

  return async function request<T = unknown>(url: string, options: RequestInit, responseType?: 'blob'): Promise<T> {
    const publicPaths = [
      '/auth/api/v1/login', '/auth/api/v1/reissue', '/auth/api/v1/logout',
      '/user/api/v1/signup', '/user/api/v1/reset/password',
    ];
    const publicPrefixes = [
      '/user/api/v1/find/', '/user/api/v1/check/duplication/',
      '/ticket/api/v1/event/', '/support/api/v1/notice/', '/support/api/v1/faq/',
    ];
    const useAuth = !publicPaths.includes(url) && !publicPrefixes.some((path) => url.startsWith(path));
    const loginSession = useAuth ? deps.storage.getItem(LOGIN_SESSION_STORAGE_KEY) : null;
    let sentToken = deps.storage.getItem('ticksy.accessToken');
    if (useAuth && !sentToken) {
      await refreshOnce();
      checkLoginSession(loginSession);
      sentToken = deps.storage.getItem('ticksy.accessToken');
      if (!sentToken) expireLogin();
    }

    if (useAuth && sentToken) expirationNotified = false;

    const send = (token: string | null) => {
      const headers = new Headers(options.headers);

      if (!(options.body instanceof FormData) && !headers.has('Content-Type')) {
        headers.set('Content-Type', 'application/json');
      }
      if (useAuth && token) headers.set('Authorization', `Bearer ${token}`);
      return fetchResponse(url, { ...options, headers });
    };
    let response = await send(sentToken);
    if (response.status === 401 && useAuth && sentToken) {
      checkLoginSession(loginSession);
      // 동시에 발생한 401은 refresh를 공유하고, 늦게 도착한 401은 이미 갱신된 토큰을 사용한다.
      if (deps.storage.getItem('ticksy.accessToken') === sentToken) {
        await refreshOnce();
      }

      checkLoginSession(loginSession);
      const refreshedToken = deps.storage.getItem('ticksy.accessToken');
      if (!refreshedToken) expireLogin();
      sentToken = refreshedToken;
      response = await send(sentToken);
      if (response.status === 401 && deps.storage.getItem('ticksy.accessToken') === sentToken) expireLogin();
    }

    if (useAuth && await isAuthenticationFailure(response)) {
      // 이전 요청의 늦은 오류가 새 로그인에서 받은 토큰을 지우지 않도록 한다.
      const currentToken = deps.storage.getItem('ticksy.accessToken');
      if (!currentToken || currentToken === sentToken) expireLogin();
    }

    if (!response.ok) return responseError(response);
    if (response.status === 204) return undefined as T;

    if (responseType === 'blob') return await response.blob() as T;

    const text = await response.text();
    return text ? JSON.parse(text) as T : undefined as T;
  };
}
