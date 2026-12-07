import { useCallback, useEffect, useId, useRef, useState, type ReactElement } from 'react';
import type { createAuthenticatedRequest } from './authenticatedRequest';
import './HeaderNotifications.css';

type Request = ReturnType<typeof createAuthenticatedRequest>;
type Notification = {
  notificationId: number;
  type: string;
  explanationId: number | null;
  title: string;
  messagePreview: string | null;
  requestedAt: string;
  isUnread: boolean;
};
type NotificationResponse = Omit<Notification, 'isUnread'> & { readAt: string | null };
type ListState =
  | { status: 'loading' }
  | { status: 'ready'; notifications: Notification[] }
  | { status: 'error' };

const endpoint: string = '/ticket/api/v1/notifications';
const latestLimit: number = 5;
const refreshIntervalMs: number = 30_000;
const requestedTime: Intl.DateTimeFormat = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul', dateStyle: 'medium', timeStyle: 'short', hourCycle: 'h23',
});

function notificationPreview(notification: Notification): string {
  return notification.messagePreview?.trim() || (notification.type === 'EXPLANATION_REQUESTED'
    ? '마이티켓에서 소명 요청 내용을 확인해 주세요.'
    : '');
}

export default function HeaderNotifications({ request, onOpenExplanation }: {
  request: Request;
  onOpenExplanation: (explanationId: number) => void;
}): ReactElement {
  const [hasUnread, setHasUnread] = useState<boolean>(false);
  const [isOpen, setIsOpen] = useState<boolean>(false);
  const [list, setList] = useState<ListState>({ status: 'loading' });
  const [isReading, setIsReading] = useState<boolean>(false);
  const [readError, setReadError] = useState<string>('');
  const panelId: string = useId();
  const container = useRef<HTMLDivElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const unreadRequest = useRef<AbortController | null>(null);
  const listRequest = useRef<AbortController | null>(null);
  const readRequest = useRef<AbortController | null>(null);

  const refreshUnread = useCallback(async (): Promise<void> => {
    unreadRequest.current?.abort();
    const controller: AbortController = new AbortController();
    unreadRequest.current = controller;

    try {
      const result: { hasUnread: boolean } = await request(`${endpoint}/unread`, {
        method: 'GET', signal: controller.signal,
      });
      if (!controller.signal.aborted) setHasUnread(result.hasUnread);
    } catch {
      // 일시적인 조회 실패 시 마지막으로 확인한 미읽음 상태를 표시한다.
    }
  }, [request]);

  useEffect(() => {
    function refreshWhenVisible(): void {
      if (!document.hidden) void refreshUnread();
    }

    void refreshUnread();
    const timer: number = window.setInterval(refreshWhenVisible, refreshIntervalMs);
    document.addEventListener('visibilitychange', refreshWhenVisible);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', refreshWhenVisible);
      unreadRequest.current?.abort();
      listRequest.current?.abort();
      readRequest.current?.abort();
    };
  }, [refreshUnread]);

  const close = useCallback((): void => {
    listRequest.current?.abort();
    readRequest.current?.abort();
    readRequest.current = null;
    setIsReading(false);
    setReadError('');
    setIsOpen(false);
  }, []);

  const closeAndRestoreFocus = useCallback((): void => {
    close();
    trigger.current?.focus();
  }, [close]);

  useEffect(() => {
    if (!isOpen) return;

    function closeOutside(event: PointerEvent): void {
      if (event.target instanceof Node && !container.current?.contains(event.target)) close();
    }

    function closeOnEscape(event: KeyboardEvent): void {
      if (event.key !== 'Escape' || !container.current?.contains(document.activeElement)) return;
      event.preventDefault();
      closeAndRestoreFocus();
    }

    document.addEventListener('pointerdown', closeOutside);
    document.addEventListener('keydown', closeOnEscape);
    return () => {
      document.removeEventListener('pointerdown', closeOutside);
      document.removeEventListener('keydown', closeOnEscape);
    };
  }, [close, closeAndRestoreFocus, isOpen]);

  async function loadLatest(): Promise<void> {
    listRequest.current?.abort();
    const controller: AbortController = new AbortController();
    listRequest.current = controller;
    setList({ status: 'loading' });

    try {
      const result: { content: NotificationResponse[] } = await request(`${endpoint}?page=0&size=${latestLimit}`, {
        method: 'GET', signal: controller.signal,
      });
      if (!controller.signal.aborted) {
        const notifications: Notification[] = result.content.slice(0, latestLimit)
          .map(({ readAt, ...notification }) => ({ ...notification, isUnread: readAt === null }));
        setList({ status: 'ready', notifications });
      }
    } catch {
      if (!controller.signal.aborted) setList({ status: 'error' });
    }
  }

  function togglePanel(): void {
    if (isOpen) {
      close();
      return;
    }

    setIsOpen(true);
    void refreshUnread();
    void loadLatest();
  }

  async function openNotification(notification: Notification): Promise<void> {
    if (readRequest.current) return;
    setReadError('');

    if (notification.isUnread) {
      const controller: AbortController = new AbortController();
      readRequest.current = controller;
      setIsReading(true);
      try {
        await request<void>(`${endpoint}/${notification.notificationId}/read`, {
          method: 'PUT', signal: controller.signal,
        });
        if (controller.signal.aborted) return;

        setList((current) => current.status === 'ready' ? {
          status: 'ready',
          notifications: current.notifications.map((item) => item.notificationId === notification.notificationId
            ? { ...item, isUnread: false }
            : item),
        } : current);
        void refreshUnread();
      } catch {
        if (!controller.signal.aborted) setReadError('알림을 읽음 처리하지 못했습니다. 다시 시도해 주세요.');
        return;
      } finally {
        if (readRequest.current === controller) {
          readRequest.current = null;
          setIsReading(false);
        }
      }
    }

    if (notification.explanationId != null) {
      close();
      onOpenExplanation(notification.explanationId);
    }
  }

  return (
    <div className="header-notifications" ref={container}>
      <button
        type="button"
        className="header-notifications-trigger"
        aria-label={hasUnread ? '알림, 읽지 않은 알림 있음' : '알림'}
        aria-expanded={isOpen}
        aria-controls={isOpen ? panelId : undefined}
        onClick={togglePanel}
        ref={trigger}
      >
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4" />
        </svg>
        {hasUnread && <span className="header-notifications-dot" aria-hidden="true" />}
      </button>

      {isOpen && (
        <section
          className="header-notifications-panel"
          id={panelId}
          aria-labelledby={`${panelId}-title`}
          aria-busy={list.status === 'loading' || isReading}
        >
          <div className="header-notifications-heading">
            <h2 id={`${panelId}-title`}>알림</h2>
            <button type="button" className="header-notifications-close" aria-label="알림 닫기" onClick={closeAndRestoreFocus}>
              <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" aria-hidden="true">
                <path d="m5 5 10 10M15 5 5 15" />
              </svg>
            </button>
          </div>
          {list.status === 'loading' && <p className="header-notifications-state" role="status">알림을 불러오는 중입니다.</p>}
          {list.status === 'error' && (
            <div className="header-notifications-state">
              <p role="alert">알림을 불러오지 못했습니다.</p>
              <button type="button" onClick={() => void loadLatest()}>다시 시도</button>
            </div>
          )}
          {readError && <p className="header-notifications-read-error" role="alert">{readError}</p>}
          {list.status === 'ready' && (list.notifications.length === 0 ? (
            <p className="header-notifications-state">표시할 알림이 없습니다.</p>
          ) : (
            <ul className="header-notifications-list" aria-label="최근 알림" tabIndex={0}>
              {list.notifications.map((notification: Notification) => {
                const preview: string = notificationPreview(notification);
                return (
                  <li key={notification.notificationId} className={notification.isUnread ? 'is-unread' : undefined}>
                    <button type="button" className="header-notifications-item" disabled={isReading}
                      onClick={() => void openNotification(notification)}>
                      <span className="header-notifications-item-heading">
                        <strong>{notification.title}</strong>
                        <time dateTime={notification.requestedAt}>
                          {requestedTime.format(new Date(notification.requestedAt))}
                        </time>
                      </span>
                      {preview && <span className="header-notifications-preview">{preview}</span>}
                    </button>
                  </li>
                );
              })}
            </ul>
          ))}
        </section>
      )}
    </div>
  );
}
