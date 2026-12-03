import assert from 'node:assert/strict';
import fs from 'node:fs';
import test from 'node:test';
import { JSDOM } from 'jsdom';
import React, { act } from 'react';
import ts from 'typescript';

const dom = new JSDOM('<div id="root"></div>', { url: 'http://localhost', pretendToBeVisual: true });
globalThis.window = dom.window;
globalThis.document = dom.window.document;
globalThis.Node = dom.window.Node;
globalThis.IS_REACT_ACT_ENVIRONMENT = true;

const { createRoot } = await import('react-dom/client');
let source = ts.transpileModule(fs.readFileSync(new URL('../src/HeaderNotifications.tsx', import.meta.url), 'utf8'), {
  compilerOptions: { jsx: ts.JsxEmit.ReactJSX, module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
}).outputText.replace(/import ['"][^'"]+\.css['"];?/g, '');
for (const name of ['react', 'react/jsx-runtime']) {
  const resolved = `from '${import.meta.resolve(name)}'`;
  source = source.replaceAll(`from "${name}"`, resolved).replaceAll(`from '${name}'`, resolved);
}
const HeaderNotifications = (await import(`data:text/javascript;base64,${Buffer.from(source).toString('base64')}`)).default;
const endpoint = '/ticket/api/v1/notifications';
const trigger = () => document.querySelector('.header-notifications-trigger');
const panel = () => document.querySelector('.header-notifications-panel');

async function mount(request, onOpenExplanation = () => {}) {
  document.body.innerHTML = '<div id="root"></div>';
  const root = createRoot(document.getElementById('root'));
  await act(async () => root.render(React.createElement(HeaderNotifications, { request, onOpenExplanation })));
  return async () => act(async () => root.unmount());
}

test('미읽음 상태를 로그인 직후, 30초 주기, 목록을 열 때 갱신하고 최초 소명 안내를 보여준다', async () => {
  const calls = [];
  let hasUnread = false;
  let poll;
  let cleared = false;
  const originalSetInterval = window.setInterval;
  const originalClearInterval = window.clearInterval;
  window.setInterval = (callback, delay) => {
    assert.equal(delay, 30_000);
    poll = callback;
    return 101;
  };
  window.clearInterval = (id) => { cleared = id === 101; };
  const close = await mount(async (url, options) => {
    calls.push([url, options.method]);
    if (url === `${endpoint}/unread`) return { hasUnread };
    return {
      content: [{
        notificationId: 8, type: 'EXPLANATION_REQUESTED', title: '소명 요청',
        messagePreview: '  ', requestedAt: '2026-12-02T03:10:00Z', readAt: null,
      }],
      page: { number: 0, totalPages: 1 },
    };
  });

  try {
    assert.equal(trigger().getAttribute('aria-label'), '알림');
    assert.deepEqual(calls, [[`${endpoint}/unread`, 'GET']]);

    hasUnread = true;
    await act(async () => poll());
    assert.ok(document.querySelector('.header-notifications-dot'));

    await act(async () => { trigger().focus(); trigger().click(); });
    assert.equal(trigger().getAttribute('aria-expanded'), 'true');
    assert.ok(panel().textContent.includes('소명 요청'));
    assert.ok(panel().textContent.includes('마이티켓에서 소명 요청 내용을 확인해 주세요.'));
    assert.match(panel().querySelector('time').textContent, /12:10/);
    assert.deepEqual(calls.slice(2), [[`${endpoint}/unread`, 'GET'], [`${endpoint}?page=0&size=5`, 'GET']]);
    assert.ok(document.querySelector('.header-notifications-dot'));

    await act(async () => document.dispatchEvent(new window.KeyboardEvent('keydown', { key: 'Escape' })));
    assert.equal(panel(), null);
  } finally {
    await close();
    window.setInterval = originalSetInterval;
    window.clearInterval = originalClearInterval;
  }

  assert.equal(cleared, true);
});

test('최신 알림 5개만 표시하고 닫기 버튼으로 목록을 닫는다', async () => {
  const close = await mount(async (url) => {
    if (url === `${endpoint}/unread`) return { hasUnread: true };
    assert.equal(url, `${endpoint}?page=0&size=5`);
    return {
      content: Array.from({ length: 6 }, (_, index) => ({
        notificationId: 6 - index, type: 'NOTICE', title: `공지 ${6 - index}`,
        messagePreview: null, requestedAt: '2026-12-02T03:10:00Z', readAt: null,
      })),
    };
  });

  try {
    await act(async () => trigger().click());
    assert.deepEqual([...panel().querySelectorAll('li strong')].map((item) => item.textContent),
      ['공지 6', '공지 5', '공지 4', '공지 3', '공지 2']);
    await act(async () => panel().querySelector('button[aria-label="알림 닫기"]').click());
    assert.equal(panel(), null);
    assert.equal(document.activeElement, trigger());
  } finally {
    await close();
  }
});

test('목록을 닫고 다시 열면 이전 요청의 응답으로 새 목록을 덮어쓰지 않는다', async () => {
  const pending = [];
  const close = await mount(async (url, options) => {
    if (url === `${endpoint}/unread`) return { hasUnread: true };
    return new Promise((resolve) => pending.push({ resolve, signal: options.signal }));
  });

  try {
    await act(async () => trigger().click());
    await act(async () => trigger().click());
    assert.ok(pending[0].signal.aborted);
    await act(async () => trigger().click());
    await act(async () => pending[1].resolve({ content: [], page: { number: 0, totalPages: 0 } }));
    await act(async () => pending[0].resolve({
      content: [{ notificationId: 1, title: '이전 응답', requestedAt: '2026-12-02T03:10:00Z', readAt: null }],
      page: { number: 0, totalPages: 1 },
    }));
    assert.ok(panel().textContent.includes('표시할 알림이 없습니다.'));
    assert.ok(!panel().textContent.includes('이전 응답'));
  } finally {
    await close();
  }
});

test('읽음 처리 뒤 서버의 미읽음 상태로 빨간 점을 갱신하고 소명 상세를 연다', async () => {
  const calls = [];
  const unread = new Set([8, 9]);
  const notifications = [
    { notificationId: 8, explanationId: null, type: 'NOTICE', title: '공지' },
    { notificationId: 9, explanationId: 47, type: 'REEXPLANATION_REQUESTED', title: '재소명 요청' },
  ].map((item) => ({ ...item, messagePreview: null, requestedAt: '2026-12-02T03:10:00Z', readAt: null }));
  const close = await mount(async (url, options) => {
    calls.push([options.method, url]);
    if (url === `${endpoint}/unread`) return { hasUnread: unread.size > 0 };
    if (options.method === 'PUT') {
      const id = Number(url.split('/').at(-2));
      assert.equal(unread.delete(id), true);
      return;
    }
    return { content: notifications };
  }, (explanationId) => calls.push(['NAVIGATE', explanationId]));

  try {
    await act(async () => trigger().click());
    calls.length = 0;

    await act(async () => panel().querySelectorAll('.header-notifications-item')[0].click());
    assert.deepEqual(calls, [['PUT', `${endpoint}/8/read`], ['GET', `${endpoint}/unread`]]);
    assert.ok(document.querySelector('.header-notifications-dot'));
    assert.equal(panel().querySelectorAll('.is-unread').length, 1);

    calls.length = 0;
    await act(async () => panel().querySelectorAll('.header-notifications-item')[1].click());
    assert.deepEqual(calls, [['PUT', `${endpoint}/9/read`], ['GET', `${endpoint}/unread`], ['NAVIGATE', 47]]);
    assert.equal(document.querySelector('.header-notifications-dot'), null);
    assert.equal(panel(), null);
  } finally {
    await close();
  }
});

test('읽음 처리에 실패하면 목록을 유지하고 상세로 이동하지 않는다', async () => {
  const close = await mount(async (url, options) => {
    if (url === `${endpoint}/unread`) return { hasUnread: true };
    if (options.method === 'PUT') throw new Error('request failed');
    return { content: [{
      notificationId: 7, explanationId: 47, type: 'EXPLANATION_REQUESTED', title: '소명 요청',
      messagePreview: null, requestedAt: '2026-12-02T03:10:00Z', readAt: null,
    }] };
  }, () => assert.fail('실패한 요청으로 이동하면 안 된다'));

  try {
    await act(async () => trigger().click());
    await act(async () => panel().querySelector('.header-notifications-item').click());
    assert.match(panel().querySelector('[role="alert"]').textContent, /읽음 처리하지 못했습니다/);
    assert.ok(panel().querySelector('.is-unread'));
    assert.ok(document.querySelector('.header-notifications-dot'));
  } finally {
    await close();
  }
});
