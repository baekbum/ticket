import { useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react';
import { adminFetch } from './api';
import CancellationReservationPicker, { type CancellationTarget } from './CancellationReservationPicker';
import TicketingSanctionPanel, { type SanctionResult } from './TicketingSanctionPanel';
import { detectionLabels, detectionLogEndpoint, type LogDetail } from './ticketingDetection';
import './TicketingDetectionLogs.css';
import './TicketingExplanations.css';

const endpoint = '/audit/api/v1/manage/ticketing-explanations';
const statuses: Record<string, string> = {
  PENDING_REVIEW: '검토 대기', DISMISSED: '검토 종료', EXPLANATION_REQUESTED: '소명 대기',
  EXPLANATION_SUBMITTED: '제출 완료', REEXPLANATION_REQUESTED: '재소명 대기',
  EXPLANATION_ACCEPTED: '승인', VIOLATION_CONFIRMED: '반려',
};
const actions: Record<string, string> = {
  REQUEST: '소명 요청', SUBMIT: '소명 제출', REQUEST_AGAIN: '재소명 요청',
  ACCEPT: '승인', REJECT: '반려', DISMISS: '검토 종료',
};
const dateTime = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul', dateStyle: 'medium', timeStyle: 'medium', hourCycle: 'h23',
});
const date = (value: string) => dateTime.format(new Date(value));
const message = (error: unknown) => error instanceof Error ? error.message : '요청에 실패했습니다.';
const method = (payload: object): RequestInit => ({
  method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload),
});

type Explanation = {
  id: number; detectionLogId: number; eventId: number; userId: string; detectionType: string;
  detectedAt: string; explanationRequestedAt: string | null; status: string; currentRound: number;
};
type Attachment = { id: number; originalName: string };
type Detail = {
  explanation: Explanation;
  history: { action: string; round: number; actorId: string; note: string | null; createdAt: string }[];
  submissions: { id: number; round: number; body: string; submittedAt: string; attachments: Attachment[] }[];
  cancellationTarget: CancellationTarget | null;
  sanction: SanctionResult | null;
};
type Page = { content: Explanation[]; page: { totalPages: number; totalElements: number } };
type Popup = { type: 'create'; id: number } | { type: 'detail'; id: number };
type Decision = 'ACCEPT' | 'REQUEST_AGAIN' | 'REJECT';

const emptyFilters = { eventId: '', userId: '', status: '' };

async function data<T>(path: string, request?: RequestInit): Promise<T> {
  const response = await adminFetch(path, request);

  if (!response.ok) {
    const error = await response.json().catch(() => null);
    throw new Error(error?.message || (response.status === 409 ? '소명 상태가 변경되었습니다. 다시 조회해주세요.' : '요청에 실패했습니다.'));
  }

  return response.json();
}

function Status({ value }: { value: string }) {
  const statusClass = value.toLowerCase().replace(/_/g, '-');
  return <span className={`explanation-status status-${statusClass}`}>{statuses[value] ?? value}</span>;
}

function PopupDialog({ title, wide, busy, onClose, children }: {
  title: string; wide?: boolean; busy: boolean; onClose: () => void; children: ReactNode;
}) {
  const dialog = useRef<HTMLDialogElement>(null);

  useEffect(() => {
    const element = dialog.current;
    if (element && !element.open) element.showModal();
  }, []);

  return <dialog ref={dialog} className={`detection-dialog explanation-modal${wide ? ' explanation-modal-wide' : ''}`}
    aria-labelledby="explanation-popup-title" onClose={onClose} onCancel={event => { if (busy) event.preventDefault(); }}
    onClick={event => { if (!busy && event.target === event.currentTarget) event.currentTarget.close(); }}>
    <div className="explanation-modal-frame">
      <header className="explanation-modal-header">
        <h2 id="explanation-popup-title">{title}</h2>
        <button type="button" onClick={() => dialog.current?.close()} disabled={busy}>닫기</button>
      </header>
      {children}
    </div>
  </dialog>;
}

function LogSummary({ eventId, userId, detectionType, detectedAt }: {
  eventId: number; userId: string; detectionType: string; detectedAt: string;
}) {
  return <dl className="explanation-log-summary">
    <div><dt>공연 회차 ID</dt><dd>{eventId}</dd></div>
    <div><dt>사용자 ID</dt><dd>{userId}</dd></div>
    <div><dt>탐지 유형</dt><dd>{detectionLabels[detectionType] ?? detectionType}</dd></div>
    <div><dt>탐지 시각 (KST)</dt><dd>{date(detectedAt)}</dd></div>
  </dl>;
}

function CreatePopup({ logId, onCreated, onClose }: { logId: number; onCreated: (id: number) => void; onClose: () => void }) {
  const [log, setLog] = useState<LogDetail | null>(null);
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setError('');

    void data<LogDetail>(`${detectionLogEndpoint}/id/${logId}`, { signal: controller.signal })
      .then(result => { if (!controller.signal.aborted) setLog(result); })
      .catch(failure => { if (!controller.signal.aborted) setError(message(failure)); });

    return () => controller.abort();
  }, [logId, revision]);

  const eligible = log && log.eventId > 0 && log.evidence?.test !== true;

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!eligible || busy) return;

    setBusy(true);
    setError('');

    try {
      const result = await data<Explanation>(`${endpoint}/from-detection/${logId}`, method({ note: note.trim() }));
      onCreated(result.id);
    } catch (failure) {
      setError(message(failure));
      setBusy(false);
    }
  }

  return <PopupDialog title="소명 요청 작성" busy={busy} onClose={onClose}>
    <form className="explanation-create" onSubmit={submit}>
      {log ? <>
        <p className="explanation-muted">탐지 로그 #{log.id}</p>
        <LogSummary {...log} detectedAt={log.occurredAt} />
        {eligible ? <label className="explanation-field">사용자에게 전달할 안내 (선택)
          <textarea rows={5} maxLength={2000} value={note} disabled={busy} onChange={event => setNote(event.target.value)} />
        </label> : <p className="detection-error" role="alert">테스트 로그에서는 소명을 요청할 수 없습니다.</p>}
      </> : !error && <p role="status">탐지 로그를 불러오는 중입니다.</p>}
      {error && <p className="detection-error" role="alert">{error} {!log &&
        <button type="button" onClick={() => setRevision(value => value + 1)}>다시 조회</button>}</p>}
      <div className="explanation-actions explanation-actions-end">
        <button type="button" disabled={busy} onClick={onClose}>취소</button>
        <button type="submit" className="detection-primary" disabled={!eligible || busy}>{busy ? '요청 중' : '소명 요청 보내기'}</button>
      </div>
    </form>
  </PopupDialog>;
}

function DetailPopup({ id, onClose, onChanged, onOpenUser }: {
  id: number; onClose: () => void; onChanged: () => void; onOpenUser: (userId: string) => void;
}) {
  const [detail, setDetail] = useState<Detail | null>(null);
  const [log, setLog] = useState<LogDetail | null>(null);
  const [round, setRound] = useState<number | null>(null);
  const [loadError, setLoadError] = useState('');
  const [error, setError] = useState('');
  const [evidenceError, setEvidenceError] = useState('');
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [sanctionBusy, setSanctionBusy] = useState(false);
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setDetail(null);
    setLog(null);
    setLoadError('');
    setEvidenceError('');

    const options = { signal: controller.signal };
    void data<Detail>(`${endpoint}/${id}`, options).then(result => {
      if (controller.signal.aborted) return;

      setDetail(result);
      setRound(null);

      void data<LogDetail>(`${detectionLogEndpoint}/id/${result.explanation.detectionLogId}`, options)
        .then(evidence => { if (!controller.signal.aborted) setLog(evidence); })
        .catch(() => { if (!controller.signal.aborted) setEvidenceError('탐지 근거를 불러오지 못했습니다.'); });
    }).catch(failure => { if (!controller.signal.aborted) setLoadError(message(failure)); });

    return () => controller.abort();
  }, [id, revision]);

  async function review(decision: Decision) {
    if (!detail || busy || (decision !== 'ACCEPT' && !note.trim())) return;

    setBusy(true);
    setError('');

    try {
      await data<Explanation>(`${endpoint}/${id}/review`, method({
        decision, round: detail.explanation.currentRound, note: note.trim(),
      }));

      setNote('');
      setRevision(value => value + 1);
      onChanged();
    } catch (failure) {
      setError(message(failure));
    } finally {
      setBusy(false);
    }
  }

  async function download(file: Attachment) {
    try {
      const response = await adminFetch(`${endpoint}/${id}/attachments/${file.id}`);
      if (!response.ok) throw new Error('첨부 파일을 다운로드하지 못했습니다.');

      const url = URL.createObjectURL(await response.blob());
      const link = document.createElement('a');
      link.href = url;
      link.download = file.originalName;
      link.click();

      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (failure) {
      setError(message(failure));
    }
  }

  const currentRound = detail?.explanation.currentRound;
  const selectedRound = round ?? currentRound;
  const rounds = detail ? [...new Set([
    detail.explanation.currentRound,
    ...detail.history.map(item => item.round),
    ...detail.submissions.map(item => item.round),
  ])].sort((a, b) => b - a) : [];

  const submission = detail?.submissions.find(item => item.round === selectedRound);
  const history = detail?.history.filter(item => item.round === selectedRound) ?? [];
  const request = history.find(item => item.action === 'REQUEST' || item.action === 'REQUEST_AGAIN');

  const canReview = detail?.explanation.status === 'EXPLANATION_SUBMITTED' && selectedRound === currentRound;

  return <PopupDialog title={`소명 상세 · #${id}`} wide busy={busy || sanctionBusy} onClose={onClose}>
    {loadError ? <p className="explanation-placeholder detection-error" role="alert">{loadError}{' '}
      <button type="button" onClick={() => setRevision(value => value + 1)}>다시 조회</button></p>
      : !detail ? <p className="explanation-placeholder" role="status">소명 상세를 불러오는 중입니다.</p>
      : <>
        <div className="explanation-modal-overview">
          <LogSummary {...detail.explanation} />
          <Status value={detail.explanation.status} />
        </div>
        <div className="explanation-modal-columns">
          <nav className="explanation-rounds" aria-label="소명 회차">
            <h3>소명 목록</h3>
            <ul>{rounds.map(item => {
              const entry = detail.submissions.find(value => value.round === item);
              return <li key={item}><button type="button" disabled={busy}
                aria-current={item === selectedRound ? 'true' : undefined} onClick={() => setRound(item)}>
                <strong>{item > 0 ? `${item}차 소명` : '최초 소명'}</strong>
                <span>{entry ? date(entry.submittedAt) : '제출 대기'}</span>
              </button></li>;
            })}</ul>
          </nav>
          <section className="explanation-round-detail" aria-label="선택한 소명 상세">
            <div className="explanation-round-body">
              <h3>{selectedRound ? `${selectedRound}차 소명 상세` : '소명 상세'}</h3>
              <div className="explanation-conversation">
                <section className="explanation-message explanation-message-request" aria-labelledby="explanation-request-title">
                  <div className="explanation-message-header">
                    <h4 id="explanation-request-title">관리자가 보낸 내용</h4>
                    {request && <span className="explanation-muted">{actions[request.action]} · {request.actorId} · {date(request.createdAt)}</span>}
                  </div>
                  {request?.note ? <p className="explanation-note">{request.note}</p>
                    : <p className="explanation-muted">등록된 안내 문구가 없습니다.</p>}
                </section>
                <section className="explanation-message explanation-message-reply" aria-labelledby="explanation-reply-title">
                  <div className="explanation-message-header">
                    <h4 id="explanation-reply-title">사용자 답변 및 첨부 파일</h4>
                    {submission && <span className="explanation-muted">{date(submission.submittedAt)}</span>}
                  </div>
                  {submission ? <>
                    <p className="explanation-note">{submission.body}</p>
                    {submission.attachments.length > 0 && <ul className="explanation-files">
                      {submission.attachments.map(file => <li key={file.id}>
                        <button type="button" onClick={() => void download(file)}>
                          <i className="ti ti-paperclip" aria-hidden="true" /> {file.originalName} 다운로드
                        </button>
                      </li>)}
                    </ul>}
                  </> : <p className="explanation-muted">사용자 답변을 기다리고 있습니다.</p>}
                </section>
              </div>
              <details className="explanation-evidence">
                <summary>탐지 근거 · 로그 #{detail.explanation.detectionLogId}</summary>
                {log && (Object.keys(log.evidence ?? {}).length > 0
                  ? <pre>{JSON.stringify(log.evidence, null, 2)}</pre> : <p>추가로 기록된 근거가 없습니다.</p>)}
                {evidenceError && <p className="detection-error" role="alert">{evidenceError}</p>}
              </details>
              {history.some(item => item !== request) && <details className="explanation-evidence">
                <summary>처리 이력</summary>
                <ul className="explanation-history">{history.filter(item => item !== request).map((item, index) => <li key={index}>
                  <strong>{actions[item.action] ?? item.action}</strong> · {item.actorId} · {date(item.createdAt)}
                  {item.note && <p className="explanation-note">{item.note}</p>}
                </li>)}</ul>
              </details>}
              {detail.explanation.status === 'VIOLATION_CONFIRMED' && <>
                {!detail.sanction && !sanctionBusy && <CancellationReservationPicker
                  caseId={id} userId={detail.explanation.userId} eventId={detail.explanation.eventId} target={detail.cancellationTarget}
                  onSelected={cancellationTarget => setDetail(previous => previous && { ...previous, cancellationTarget })}
                  onReload={() => setRevision(value => value + 1)} />}
                <div className="explanation-actions explanation-actions-end">
                  <button type="button" disabled={sanctionBusy} onClick={() => onOpenUser(detail.explanation.userId)}>사용자 관리에서 보기</button>
                </div>
                {detail.cancellationTarget && <TicketingSanctionPanel
                  key={detail.cancellationTarget.reservationId}
                  caseId={id}
                  reservationId={detail.cancellationTarget.reservationId}
                  result={detail.sanction}
                  onResult={sanction => setDetail(previous => previous && { ...previous, sanction })}
                  onBusy={setSanctionBusy}
                  onReload={() => setRevision(value => value + 1)} />}
              </>}
            </div>
            {error && <p className="explanation-action-error detection-error" role="alert">{error}{' '}
              <button type="button" onClick={() => { setError(''); setRevision(value => value + 1); }}>다시 조회</button></p>}
            {canReview && <div className="explanation-review">
              <label className="explanation-field">판정 사유
                <textarea rows={2} maxLength={2000} value={note} disabled={busy} onChange={event => setNote(event.target.value)} />
              </label>
              <div className="explanation-actions explanation-review-actions">
                <span className="explanation-muted">재소명 요청과 반려에는 사유가 필요합니다.</span>
                <div className="explanation-actions">
                  <button type="button" disabled={busy || !note.trim()} onClick={() => void review('REQUEST_AGAIN')}>재소명 요청</button>
                  <button type="button" disabled={busy || !note.trim()} onClick={() => void review('REJECT')}>반려</button>
                  <button type="button" className="detection-primary" disabled={busy} onClick={() => void review('ACCEPT')}>승인</button>
                </div>
              </div>
            </div>}
          </section>
        </div>
      </>}
  </PopupDialog>;
}

export default function TicketingExplanations({ initialId, initialLogId, onClearInitialPopup, onOpenUser }: {
  initialId: number | null; initialLogId: number | null; onClearInitialPopup: () => void;
  onOpenUser: (userId: string) => void;
}) {
  const [popup, setPopup] = useState<Popup | null>(() => initialLogId != null ? { type: 'create', id: initialLogId }
    : initialId != null ? { type: 'detail', id: initialId } : null);
  const [filters, setFilters] = useState(emptyFilters);
  const [search, setSearch] = useState({ ...emptyFilters, page: 0 });
  const [list, setList] = useState<Page | null>(null);
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setList(null);
    setError('');

    const query = new URLSearchParams({ page: String(search.page), size: '20' });
    if (search.eventId) query.set('eventId', search.eventId);
    if (search.userId) query.set('userId', search.userId);
    if (search.status) query.set('status', search.status);

    void data<Page>(`${endpoint}?${query}`, { signal: controller.signal })
      .then(result => { if (!controller.signal.aborted) setList(result); })
      .catch(failure => { if (!controller.signal.aborted) setError(message(failure)); });

    return () => controller.abort();
  }, [search, revision]);

  function searchList(event: FormEvent) {
    event.preventDefault();
    setSearch({ ...filters, eventId: filters.eventId.trim(), userId: filters.userId.trim(), page: 0 });
  }

  function closePopup() {
    setPopup(null);
    if (initialId != null || initialLogId != null) onClearInitialPopup();
  }

  function openCreated(id: number) {
    onClearInitialPopup();
    setPopup({ type: 'detail', id });
    setRevision(value => value + 1);
  }

  function openDetail(id: number) {
    setPopup({ type: 'detail', id });
  }

  const totalPages = Math.max(list?.page.totalPages ?? 0, 1);

  return <section className="detection-logs explanation-dashboard">
    <header className="detection-header"><h1>티켓팅 소명 관리</h1></header>
    <form className="detection-filters" onSubmit={searchList}>
      <label>공연 회차 ID<input inputMode="numeric" pattern="[0-9]*" value={filters.eventId}
        onChange={event => setFilters(value => ({ ...value, eventId: event.target.value }))} /></label>
      <label>사용자 ID<input maxLength={50} value={filters.userId}
        onChange={event => setFilters(value => ({ ...value, userId: event.target.value }))} /></label>
      <label>상태<select value={filters.status} onChange={event => setFilters(value => ({ ...value, status: event.target.value }))}>
        <option value="">전체</option>
        {Object.entries(statuses).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
      </select></label>
      <div className="detection-filter-actions">
        <button type="button" onClick={() => { setFilters(emptyFilters); setSearch({ ...emptyFilters, page: 0 }); }}>초기화</button>
        <button type="submit" className="detection-primary">조회</button>
      </div>
    </form>
    <div className="detection-results"><div className="detection-table-wrap">
      <table className="detection-table explanation-table" aria-label="티켓팅 소명 목록" aria-busy={!list && !error}>
        <thead><tr><th scope="col">소명 ID</th><th scope="col">공연 회차 ID</th><th scope="col">사용자 ID</th>
          <th scope="col">탐지 유형</th><th scope="col">요청 시각 (KST)</th><th scope="col">상태</th><th scope="col">상세</th></tr></thead>
        <tbody>
          {error ? <tr><td className="detection-state" colSpan={7}><span role="alert" className="detection-error">{error}</span>{' '}
            <button type="button" onClick={() => setRevision(value => value + 1)}>다시 조회</button></td></tr>
            : !list ? <tr><td className="detection-state" colSpan={7}><span role="status">소명 목록을 불러오는 중입니다.</span></td></tr>
            : list.content.length === 0 ? <tr><td className="detection-state" colSpan={7}>조회된 소명 건이 없습니다.</td></tr>
            : list.content.map(item => <tr key={item.id} className="detection-row" onClick={() => openDetail(item.id)}>
              <td>#{item.id}</td><td>{item.eventId}</td><td className="detection-user">{item.userId}</td>
              <td>{detectionLabels[item.detectionType] ?? item.detectionType}</td>
              <td>{item.explanationRequestedAt ? date(item.explanationRequestedAt) : '—'}</td>
              <td><Status value={item.status} /></td>
              <td><button type="button" aria-label={`소명 ${item.id} 상세 보기`} onClick={event => {
                event.stopPropagation(); openDetail(item.id);
              }}>상세 보기</button></td>
            </tr>)}
        </tbody>
      </table>
    </div></div>
    <footer className="detection-pagination">
      <nav aria-label="소명 목록 페이지">
        <button type="button" aria-label="이전 페이지" disabled={search.page === 0 || !list}
          onClick={() => setSearch(value => ({ ...value, page: value.page - 1 }))}>‹</button>
        <span>{search.page + 1} / {totalPages}</span>
        <button type="button" aria-label="다음 페이지" disabled={search.page + 1 >= totalPages || !list}
          onClick={() => setSearch(value => ({ ...value, page: value.page + 1 }))}>›</button>
      </nav>
      <span className="detection-page-summary">총 <strong>{(list?.page.totalElements ?? 0).toLocaleString('ko-KR')}</strong>건</span>
    </footer>
    {popup?.type === 'create' && <CreatePopup key={popup.id} logId={popup.id} onCreated={openCreated} onClose={closePopup} />}
    {popup?.type === 'detail' && <DetailPopup key={popup.id} id={popup.id} onClose={closePopup}
      onChanged={() => setRevision(value => value + 1)} onOpenUser={onOpenUser} />}
  </section>;
}
