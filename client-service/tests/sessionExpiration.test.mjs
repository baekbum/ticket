import assert from 'node:assert/strict';
import { Buffer } from 'node:buffer';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath, URL, URLSearchParams } from 'node:url';
import test from 'node:test';
import ts from 'typescript';
import { JSDOM } from 'jsdom';
import React, { act } from 'react';

const dom = new JSDOM('<div id="root"></div>', { url: 'https://localhost/?page=myTicket' });
const { window } = dom;
const { document, sessionStorage } = window;
const { DOMException, Response } = globalThis;
globalThis.window = window;
globalThis.document = document;
globalThis.sessionStorage = sessionStorage;
globalThis.HTMLElement = dom.window.HTMLElement;
globalThis.Node = dom.window.Node;
globalThis.CustomEvent = dom.window.CustomEvent;
globalThis.IS_REACT_ACT_ENVIRONMENT = true;
dom.window.scrollTo = () => {};
dom.window.alert = () => {};
dom.window.HTMLDialogElement.prototype.showModal = function () { this.open = true; };
dom.window.HTMLDialogElement.prototype.close = function () { this.open = false; };
const { createRoot } = await import('react-dom/client');
let appInstance = 0;

// 실제 App과 화면들을 불러오되 CSS만 제외한다. 브라우저·서버 세션에는 접근하지 않는다.
function appModule() {
  const cache = new Map();
  function compile(file) {
    if (cache.has(file)) return cache.get(file);
    let source = ts.transpileModule(fs.readFileSync(file, 'utf8'), {
      compilerOptions: { jsx: ts.JsxEmit.ReactJSX, module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
    }).outputText.replace(/import ['"][^'"]+\.css['"];?/g, '');
    source = source.replace(/from (['"])([^'"]+)\1/g, (_match, _quote, specifier) => {
      if (!specifier.startsWith('.')) return `from '${import.meta.resolve(specifier)}'`;
      const base = path.resolve(path.dirname(file), specifier);
      const dependency = [base, base + '.ts', base + '.tsx'].find((candidate) => fs.existsSync(candidate));
      if (!dependency) throw new Error('Missing dependency: ' + specifier);
      return `from '${compile(dependency)}'`;
    });
    const url = 'data:text/javascript;base64,' + Buffer.from(source).toString('base64');
    cache.set(file, url);
    return url;
  }
  return compile(fileURLToPath(new URL('../src/App.tsx', import.meta.url))) + '#case-' + appInstance++;
}

test('마이티켓 인증 실패 시 사용자명을 지우고 로그인 화면과 만료 안내를 표시한다', async () => {
  for (const missingTokens of [false, true]) {
    window.history.replaceState({}, '', '/?page=myTicket');
    sessionStorage.clear();
    sessionStorage.setItem('ticksy.userName', '아이유');
    sessionStorage.setItem('ticksy.activeToken.1', 'active');
    if (!missingTokens) {
      sessionStorage.setItem('ticksy.accessToken', 'expired');
      sessionStorage.setItem('ticksy.refreshToken', 'rejected');
    }
    window.fetch = async (_url, options) => {
      if (options?.signal?.aborted) throw new DOMException('Aborted', 'AbortError');
      return new Response('{}', { status: 401 });
    };
    const App = (await import(appModule())).default;
    const root = createRoot(document.getElementById('root'));
    try {
      await act(async () => { root.render(React.createElement(App)); });
      assert.equal(new URLSearchParams(window.location.search).get('page'), 'login', `missingTokens=${missingTokens}`);
      assert.equal(sessionStorage.getItem('ticksy.userName'), null);
      assert.equal(sessionStorage.getItem('ticksy.accessToken'), null);
      assert.equal(sessionStorage.getItem('ticksy.activeToken.1'), 'active');
      assert.ok(document.querySelector('input[type="password"]'), 'Login form must be shown');
      assert.match(document.body.textContent, /세션이 만료되었습니다\. 다시 로그인해주세요\./);
      assert.doesNotMatch(document.body.textContent, /아이유님 환영합니다/);
    } finally {
      await act(async () => { root.unmount(); });
    }
  }
});

test('좌석 선택 팝업에서 세션 만료를 확인하면 메인 창으로 돌아간다', async () => {
  for (const openerAvailable of [true, false]) {
    const mainDom = new JSDOM('', { url: 'https://localhost/?page=eventDetail&eventGroupCode=concert' });
    const mainStorage = mainDom.window.sessionStorage;
    const credentials = {
      'ticksy.accessToken': 'expired',
      'ticksy.refreshToken': 'rejected',
      'ticksy.userName': '아이유',
    };
    const actions = [];
    window.history.replaceState({}, '', '/?page=bookingWindow&eventId=1&activeToken=active&activeTokenExpiresAt=2099-01-01');
    sessionStorage.clear();
    for (const [key, value] of Object.entries(credentials)) {
      sessionStorage.setItem(key, value);
      mainStorage.setItem(key, value);
    }
    mainStorage.setItem('ticksy.loginSessionId', 'booking-session');
    sessionStorage.setItem('ticksy.loginSessionId', 'booking-session');
    const originalClose = window.close;
    window.close = () => actions.push('close');
    window.opener = openerAvailable ? {
      closed: false,
      sessionStorage: mainStorage,
      location: {
        origin: mainDom.window.location.origin,
        href: mainDom.window.location.href,
        replace: (url) => actions.push(url),
      },
    } : null;
    window.fetch = async () => new Response('{}', { status: 401 });

    const root = createRoot(document.getElementById('root'));
    try {
      const App = (await import(appModule())).default;
      await act(async () => { root.render(React.createElement(App)); });
      const alert = document.querySelector('[role="alertdialog"]');
      assert.match(alert.textContent, /세션이 만료되었습니다\. 다시 로그인해주세요\./);
      assert.equal(new URLSearchParams(window.location.search).get('page'), 'bookingWindow');
      assert.equal(document.querySelector('input[type="password"]'), null);
      assert.deepEqual(actions, []);
      assert.equal(mainStorage.getItem('ticksy.userName'), openerAvailable ? null : credentials['ticksy.userName']);

      await act(async () => { alert.querySelector('button').click(); });

      if (openerAvailable) {
        assert.deepEqual(actions, ['/?page=login', 'close']);
        for (const key of Object.keys(credentials)) assert.equal(mainStorage.getItem(key), null);
        assert.equal(document.querySelector('input[type="password"]'), null);
      } else {
        assert.deepEqual(actions, []);
        assert.equal(window.location.search, '?page=login');
        assert.ok(document.querySelector('input[type="password"]'));
      }
    } finally {
      await act(async () => { root.unmount(); });
      window.close = originalClose;
      window.opener = null;
      mainDom.window.close();
    }
  }
});

test('마이티켓에서 다른 소명 알림을 누르거나 같은 알림을 다시 누르면 해당 상세가 열린다', async () => {
  window.history.replaceState({}, '', '/?page=myTicket');
  sessionStorage.clear();
  sessionStorage.setItem('ticksy.userName', '아이유');
  sessionStorage.setItem('ticksy.accessToken', 'my-access-token');
  const requestedAt = '2026-12-02T03:10:00Z';
  const rows = [81, 82].map((id) => ({
    id, eventId: id, detectionType: 'QUEUE_TOKEN_INVALID', detectedAt: requestedAt,
    explanationRequestedAt: requestedAt, status: 'EXPLANATION_REQUESTED', currentRound: 1,
  }));
  const unread = new Set([1, 2]);
  const readCalls = [];
  const json = (data) => new Response(JSON.stringify(data), { headers: { 'Content-Type': 'application/json' } });
  window.fetch = async (url, options) => {
    if (url === '/ticket/api/v1/notifications/unread') return json({ hasUnread: unread.size > 0 });
    if (url === '/ticket/api/v1/notifications?page=0&size=5') return json({
      content: rows.map((row, index) => ({
        notificationId: index + 1, explanationId: row.id, type: 'EXPLANATION_REQUESTED',
        title: `소명 요청 ${row.id}`, messagePreview: null, requestedAt, readAt: unread.has(index + 1) ? null : requestedAt,
      })),
    });
    if (options.method === 'PUT' && url.endsWith('/read')) {
      const id = Number(url.split('/').at(-2));
      readCalls.push(id);
      unread.delete(id);
      return new Response(null, { status: 204 });
    }
    if (url === '/user/api/v1/select/me') return json({ userId: 'iu', name: '아이유' });
    if (url === '/ticket/api/v1/coupon/me?filter=AVAILABLE') return json([]);
    if (url.startsWith('/ticket/api/v1/reservation/select?')) return json({ content: [], page: { totalPages: 0 } });
    if (url.startsWith('/audit/api/v1/ticketing-explanations/me?')) return json({ content: rows, page: { totalPages: 1 } });
    if (url.startsWith('/audit/api/v1/ticketing-explanations/me/')) {
      const id = Number(url.split('/').at(-1));
      return json({ explanation: rows.find((row) => row.id === id), history: [], submissions: [] });
    }
    if (url.startsWith('/ticket/api/v1/event/select/id/')) {
      return json({ title: `공연 ${url.split('/').at(-1)}` });
    }
    return new Response(null, { status: 404 });
  };

  const App = (await import(appModule())).default;
  const root = createRoot(document.getElementById('root'));
  try {
    await act(async () => root.render(React.createElement(App)));

    for (const index of [0, 1, 1]) {
      await act(async () => document.querySelector('.header-notifications-trigger').click());
      await act(async () => document.querySelectorAll('.header-notifications-item')[index].click());
      assert.equal(window.location.search, `?page=myTicket&explanationId=${rows[index].id}`);
      const dialog = document.querySelector('dialog.my-explanation-dialog[open]');
      assert.ok(dialog);
      assert.match(dialog.textContent, new RegExp(`회차 ${rows[index].eventId}`));

      await act(async () => dialog.dispatchEvent(new window.Event('close')));
      assert.equal(document.querySelector('.my-explanation-dialog'), null);
    }

    assert.deepEqual(readCalls, [1, 2]);
    assert.equal(document.querySelector('.header-notifications-dot'), null);
  } finally {
    await act(async () => root.unmount());
  }
});
