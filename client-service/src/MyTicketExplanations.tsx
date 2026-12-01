import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react';
import type { createAuthenticatedRequest } from './authenticatedRequest';
import { ticketAssetUrl } from './ticketAssetUrl';
import ExplanationRefund from './ExplanationRefund';
import './MyTicketExplanations.css';

const endpoint = '/audit/api/v1/ticketing-explanations/me';
const statuses: Record<string, string> = {
  EXPLANATION_REQUESTED: '소명 대기', EXPLANATION_SUBMITTED: '제출 완료', REEXPLANATION_REQUESTED: '재소명 대기',
  EXPLANATION_ACCEPTED: '승인', VIOLATION_CONFIRMED: '반려',
};
const actions: Record<string, string> = {
  REQUEST: '소명 요청', REQUEST_AGAIN: '재소명 요청', ACCEPT: '승인', REJECT: '반려',
};
const reasons: Record<string, string> = {
  AREA_LAYOUT_ACTIVE_TOKEN_MISSING: '대기열 검증 기록이 없는 배치도 요청',
  AREA_LAYOUT_REFRESH_LIMIT_REACHED: '배치도 새로고침 한도 도달',
  SEAT_OCCUPATION_CAPTCHA_NOT_PASSED: '캡차 미통과 상태의 좌석 선점 요청',
  PREPARE_TOO_FAST: '빠른 결제 준비 요청',
  CAPTCHA_ATTEMPT_LIMIT_REACHED: '캡차 입력 시도 한도 도달',
};
const dateTime = new Intl.DateTimeFormat('ko-KR', { timeZone: 'Asia/Seoul', dateStyle: 'medium', timeStyle: 'short', hourCycle: 'h23' });
const date = (value: string) => dateTime.format(new Date(value));
const message = (error: unknown) => error instanceof Error ? error.message : '요청에 실패했습니다.';
const reason = (type: string) => reasons[type] ?? '티켓팅 이상 활동';
const maxFiles = 3;
const maxFileSize = 3 * 1024 * 1024;

type Request = ReturnType<typeof createAuthenticatedRequest>;
type Row = {
  id: number; eventId: number; detectionType: string; detectedAt: string;
  explanationRequestedAt: string | null; status: string; currentRound: number;
};
type Page = { content: Row[]; page: { totalPages: number } };
type EventInfo = { title: string; posterUrl?: string | null; venue?: string | null };
type Attachment = { id: number; originalName: string };
type Detail = {
  explanation: Row;
  cancelledReservationId: number | null;
  history: { action: string; round: number; note: string | null; createdAt: string }[];
  submissions: { id: number; round: number; body: string; submittedAt: string; attachments: Attachment[] }[];
};

function Status({ value }: { value: string }) {
  return <span className={`my-explanation-status is-${value.toLowerCase().replace(/_/g, '-')}`}>
    {statuses[value] ?? value}
  </span>;
}

function Poster({ url }: { url?: string | null }) {
  const [failed, setFailed] = useState(false);
  return <span className="concert-list-poster my-explanation-poster" aria-hidden="true">
    {url && !failed && <img src={ticketAssetUrl(url)} alt="" loading="lazy" onError={() => setFailed(true)} />}
  </span>;
}

function ExplanationCard({ row, event, onOpen }: { row: Row; event?: EventInfo; onOpen: () => void }) {
  const requestedAt = row.explanationRequestedAt ?? row.detectedAt;
  return <li>
    <button type="button" className="concert-list-card my-explanation-card" aria-haspopup="dialog" onClick={onOpen}>
      <Poster key={event?.posterUrl} url={event?.posterUrl} />
      <span className="concert-list-info">
        <span className="my-explanation-card-heading">
          <strong>{event?.title ?? `공연 회차 ${row.eventId}`}</strong>
          <Status value={row.status} />
        </span>
        <span className="my-explanation-card-reason">{reason(row.detectionType)}</span>
        <span className="concert-list-footer">
          <span className="concert-list-meta"><small>요청 <time dateTime={requestedAt}>{date(requestedAt)}</time></small>
            <small>{event?.venue ? `${event.venue} · 회차 ${row.eventId}` : `회차 ${row.eventId}`}</small>
          </span>
          <span className="concert-list-arrow" aria-hidden="true">›</span>
        </span>
      </span>
    </button>
  </li>;
}

function ExplanationDialog({ row, event, request, onClose, onSubmitted }: {
  row: Row; event?: EventInfo; request: Request; onClose: () => void; onSubmitted: (updated: Row) => void;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [detail, setDetail] = useState<Detail | null>(null);
  const [selectedRound, setSelectedRound] = useState<number | null>(null);
  const [loadError, setLoadError] = useState('');
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);

  const [body, setBody] = useState('');
  const [files, setFiles] = useState<File[]>([]);
  const [fileError, setFileError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    const element = dialog.current;
    const previousOverflow = document.body.style.overflow;
    if (element && !element.open) element.showModal();
    document.body.style.overflow = 'hidden';
    return () => { document.body.style.overflow = previousOverflow; };
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    setLoadError('');

    void request<Detail>(`${endpoint}/${row.id}`, { signal: controller.signal })
      .then(result => { if (!controller.signal.aborted) setDetail(result); })
      .catch(failure => { if (!controller.signal.aborted) setLoadError(message(failure)); });

    return () => controller.abort();
  }, [request, row.id, revision]);

  const current = detail?.explanation ?? row;
  const activeRound = selectedRound ?? current.currentRound;

  const history = detail?.history.filter(item => item.round === activeRound) ?? [];
  const prompt = history.find(item => item.action === 'REQUEST' || item.action === 'REQUEST_AGAIN');
  const decisions = history.filter(item => item.action === 'ACCEPT' || item.action === 'REJECT');
  const submission = detail?.submissions.find(item => item.round === activeRound);

  const rounds = detail ? [...new Set([
    current.currentRound,
    ...detail.history.map(item => item.round),
    ...detail.submissions.map(item => item.round),
  ])].sort((first, second) => second - first) : [];

  const canSubmit = Boolean(detail) && activeRound === current.currentRound
    && (current.status === 'EXPLANATION_REQUESTED' || current.status === 'REEXPLANATION_REQUESTED');

  function addFiles(event: ChangeEvent<HTMLInputElement>) {
    const next = [...files, ...Array.from(event.currentTarget.files ?? [])];
    event.currentTarget.value = '';

    if (next.length > maxFiles || next.some(file => file.size > maxFileSize || file.size === 0)) {
      setFileError('스크린샷은 장당 3MB 이하로 최대 3장 첨부할 수 있습니다.');
      return;
    }

    setFileError('');
    setFiles(next);
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!canSubmit || !body.trim() || busy) return;

    setBusy(true);
    setError('');

    const form = new FormData();
    form.append('submission', new Blob([JSON.stringify({ round: activeRound, body: body.trim() })], { type: 'application/json' }));
    files.forEach(file => form.append('files', file));

    try {
      const updated = await request<Row>(`${endpoint}/${row.id}/submissions`, { method: 'POST', body: form });
      onSubmitted(updated);

      setDetail(null);
      setSelectedRound(null);
      setBody('');
      setFiles([]);
      setFileError('');
      setRevision(value => value + 1);
    } catch (failure) {
      setError(message(failure));
    } finally {
      setBusy(false);
    }
  }

  async function download(file: Attachment) {
    setError('');

    try {
      const blob = await request<Blob>(`${endpoint}/${row.id}/attachments/${file.id}`, {}, 'blob');

      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = file.originalName;
      link.click();

      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (failure) {
      setError(message(failure));
    }
  }

  return <dialog ref={dialog} className="my-explanation-dialog" aria-labelledby="my-explanation-title"
    onClose={onClose} onCancel={event => { if (busy) event.preventDefault(); }}
    onClick={event => { if (!busy && event.target === event.currentTarget) event.currentTarget.close(); }}>
    <div className="my-explanation-dialog-frame">
      <header className="my-explanation-dialog-header">
        <div>
          <h2 id="my-explanation-title">{event?.title ?? `공연 회차 ${row.eventId}`}</h2>
          <p>회차 {row.eventId} · {reason(current.detectionType)}</p>
        </div>
        <Status value={current.status} />
        <button type="button" className="my-explanation-secondary" disabled={busy} onClick={() => dialog.current?.close()}>닫기</button>
      </header>
      {loadError ? <div className="my-ticket-state" role="alert"><p>{loadError}</p>
        <button type="button" onClick={() => { setLoadError(''); setRevision(value => value + 1); }}>다시 조회</button></div>
        : !detail ? <p className="my-ticket-state" role="status">소명 상세를 불러오는 중입니다.</p>
        : <div className="my-explanation-dialog-layout">
          <nav className="my-explanation-rounds" aria-label="소명 회차">
            <h3>소명 목록</h3>
            <ul>{rounds.map(round => {
              const entry = detail.submissions.find(item => item.round === round);
              return <li key={round}><button type="button" disabled={busy} onClick={() => { setError(''); setSelectedRound(round); }}
                aria-current={round === activeRound ? 'true' : undefined}>
                <strong>{round > 0 ? `${round}차 소명` : '최초 소명'}</strong>
                <span>{entry ? date(entry.submittedAt) : '제출 대기'}</span>
              </button></li>;
            })}</ul>
          </nav>
          <div className="my-explanation-dialog-content">
            {detail.cancelledReservationId && <ExplanationRefund caseId={row.id} reservationId={detail.cancelledReservationId}
              request={request} onBusy={setBusy} />}
            <h3>{activeRound > 0 ? `${activeRound}차 소명 상세` : '소명 상세'}</h3>
            <div className="my-explanation-conversation">
              <section className="my-explanation-message my-explanation-message-request" aria-labelledby="my-explanation-request-title">
                <div className="my-explanation-message-heading">
                  <h4 id="my-explanation-request-title">관리자가 보낸 내용</h4>
                  {prompt && <span>{actions[prompt.action]} · {date(prompt.createdAt)}</span>}
                </div>
                {prompt?.note ? <p className="my-explanation-text">{prompt.note}</p>
                  : <p className="my-explanation-muted">별도 안내 문구가 없습니다.</p>}
              </section>
              <section className="my-explanation-message my-explanation-message-reply" aria-labelledby="my-explanation-reply-title">
                <div className="my-explanation-message-heading">
                  <h4 id="my-explanation-reply-title">내 답변 및 첨부 파일</h4>
                  {submission && <time dateTime={submission.submittedAt}>{date(submission.submittedAt)}</time>}
                </div>
                {submission ? <>
                  <p className="my-explanation-text">{submission.body}</p>
                  {submission.attachments.length > 0 && <ul className="my-explanation-files">
                    {submission.attachments.map(file => <li key={file.id}>
                      <button className="my-explanation-secondary" type="button" onClick={() => void download(file)}>
                        {file.originalName} 다운로드
                      </button>
                    </li>)}
                  </ul>}
                </> : canSubmit ? <form className="my-explanation-form" onSubmit={submit}>
                  <label className="my-explanation-field">소명 내용
                    <textarea required rows={4} maxLength={5000} value={body} disabled={busy}
                      onChange={event => setBody(event.target.value)} />
                  </label>
                  <div className="my-explanation-upload">
                    <label className="my-explanation-secondary my-explanation-upload-button" htmlFor="my-explanation-upload">
                      스크린샷 첨부
                    </label>
                    <input type="file" id="my-explanation-upload" accept="image/png,image/jpeg" multiple
                      aria-describedby="my-explanation-upload-help" disabled={busy} onChange={addFiles} />
                    <small id="my-explanation-upload-help">선택 사항 · PNG/JPEG · 장당 3MB, 최대 3장</small>
                  </div>
                  {files.length > 0 && <ul className="my-explanation-files my-explanation-file-selection">
                    {files.map((file, index) => <li key={index}><span>{file.name}</span>
                      <button type="button" aria-label={`${file.name} 제거`} disabled={busy}
                        onClick={() => { setFileError(''); setFiles(previous => previous.filter((_, i) => i !== index)); }}>×</button>
                    </li>)}
                  </ul>}
                  {fileError && <p className="my-explanation-error" role="alert">{fileError}</p>}
                  <div className="my-explanation-submit">
                    <button type="submit" className="my-explanation-primary" disabled={busy || !body.trim()}>
                      {busy ? '제출 중' : '소명 제출'}
                    </button>
                  </div>
                </form> : <p className="my-explanation-muted">아직 제출한 답변이 없습니다.</p>}
              </section>
            </div>
            {error && <p className="my-explanation-error" role="alert">{error}</p>}
            {decisions.length > 0 && <section className="my-explanation-decisions" aria-labelledby="my-explanation-decision-title">
              <h4 id="my-explanation-decision-title">소명 검토 결과</h4>
              <ul>{decisions.map((entry, index) => <li key={index}>
                <strong>{actions[entry.action]}</strong> <time dateTime={entry.createdAt}>{date(entry.createdAt)}</time>
                {entry.note && <p className="my-explanation-text">{entry.note}</p>}
              </li>)}</ul>
            </section>}
          </div>
        </div>}
    </div>
  </dialog>;
}

export default function MyTicketExplanations({ request }: { request: Request }) {
  const [list, setList] = useState<Page | null>(null);
  const [page, setPage] = useState(0);
  const [events, setEvents] = useState<Record<number, EventInfo>>({});
  const [selected, setSelected] = useState<number | null>(() => Number(new URLSearchParams(window.location.search).get('explanationId')) || null);
  const [linkedRow, setLinkedRow] = useState<Row | null>(null);
  const [linkError, setLinkError] = useState('');
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    const options = { signal: controller.signal };
    setList(null);
    setError('');

    void request<Page>(`${endpoint}?page=${page}&size=9`, options)
      .then(result => {
        if (controller.signal.aborted) return;

        setList(result);

        const ids = new Set(result.content.map(item => item.eventId));
        for (const id of ids) {
          void request<EventInfo>(`/ticket/api/v1/event/select/id/${id}`, options)
            .then(event => { if (!controller.signal.aborted) setEvents(previous => ({ ...previous, [id]: event })); })
            .catch(() => {});
        }
      })
      .catch(failure => { if (!controller.signal.aborted) setError(message(failure)); });

    return () => controller.abort();
  }, [page, request, revision]);

  const listedRow = list?.content.find(item => item.id === selected);
  useEffect(() => {
    if (!selected || listedRow) return;
    const controller = new AbortController();
    setLinkError('');
    void request<Detail>(`${endpoint}/${selected}`, { signal: controller.signal }).then(detail => {
      if (!controller.signal.aborted) setLinkedRow(detail.explanation);
    }).catch(() => {
      if (!controller.signal.aborted) setLinkError('안내 링크의 소명 건을 열 수 없습니다.');
    });
    return () => controller.abort();
  }, [listedRow, request, selected]);

  const selectedRow = listedRow ?? (linkedRow?.id === selected ? linkedRow : null);

  return <section className="my-explanations" aria-labelledby="my-explanations-heading">
    <h2 id="my-explanations-heading">소명 내역</h2>
    {linkError && <p role="alert">{linkError}</p>}
    {error ? <div className="my-ticket-state" role="alert"><p>{error}</p>
      <button type="button" onClick={() => setRevision(value => value + 1)}>다시 조회</button></div>
      : !list ? <p className="my-ticket-state" role="status">소명 내역을 불러오는 중입니다.</p>
      : list.content.length === 0 ? <p className="my-ticket-state">요청받은 소명 건이 없습니다.</p>
      : <ul className="concert-list my-explanation-list">{list.content.map(row => <ExplanationCard key={row.id}
        row={row} event={events[row.eventId]} onOpen={() => setSelected(row.id)} />)}</ul>}
    {list && list.page.totalPages > 1 && <nav className="my-ticket-pagination" aria-label="소명 목록 페이지">
      <button type="button" disabled={page === 0} onClick={() => setPage(value => value - 1)}>이전</button>
      <span>{page + 1} / {list.page.totalPages}</span>
      <button type="button" disabled={page + 1 >= list.page.totalPages} onClick={() => setPage(value => value + 1)}>다음</button>
    </nav>}
    {selectedRow && <ExplanationDialog key={selectedRow.id} row={selectedRow} event={events[selectedRow.eventId]} request={request}
      onClose={() => setSelected(null)} onSubmitted={updated => setList(previous => previous
        && { ...previous, content: previous.content.map(item => item.id === updated.id ? updated : item) })} />}
  </section>;
}
