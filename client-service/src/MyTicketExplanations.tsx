import { useEffect, useState, type FormEvent } from 'react';
import type { createAuthenticatedRequest } from './authenticatedRequest';
import './MyTicketExplanations.css';

const endpoint = '/audit/api/v1/ticketing-explanations/me';
const statuses: Record<string, string> = {
  EXPLANATION_REQUESTED: '소명 대기', EXPLANATION_SUBMITTED: '제출 완료', REEXPLANATION_REQUESTED: '재소명 대기',
  EXPLANATION_ACCEPTED: '승인', VIOLATION_CONFIRMED: '반려',
};
const actions: Record<string, string> = {
  REQUEST: '소명 요청', SUBMIT: '소명 제출', REQUEST_AGAIN: '재소명 요청', ACCEPT: '승인', REJECT: '반려',
};
const reasons: Record<string, string> = {
  AREA_LAYOUT_ACTIVE_TOKEN_MISSING: '대기열 검증 기록이 없는 배치도 요청',
  AREA_LAYOUT_REFRESH_LIMIT_REACHED: '배치도 새로고침 한도 도달',
  SEAT_OCCUPATION_CAPTCHA_NOT_PASSED: '캡차 미통과 상태의 좌석 선점 요청',
  PREPARE_TOO_FAST: '빠른 결제 준비 요청',
  CAPTCHA_ATTEMPT_LIMIT_REACHED: '캡차 입력 시도 한도 도달',
};
const date = (value: string) => new Date(value).toLocaleString('ko-KR', { timeZone: 'Asia/Seoul' });
const message = (error: unknown) => error instanceof Error ? error.message : '요청에 실패했습니다.';

type Row = { id: number; eventId: number; detectionType: string; detectedAt: string; status: string; currentRound: number };
type Page = { content: Row[]; page: { totalPages: number } };
type Attachment = { id: number; originalName: string };
type Detail = {
  explanation: Row;
  history: { action: string; note: string | null; createdAt: string }[];
  submissions: { id: number; round: number; body: string; submittedAt: string; attachments: Attachment[] }[];
};

export default function MyTicketExplanations({ request }: { request: ReturnType<typeof createAuthenticatedRequest> }) {
  const [list, setList] = useState<Page | null>(null);
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<number | null>(null);
  const [detail, setDetail] = useState<Detail | null>(null);
  const [eventTitle, setEventTitle] = useState('');
  const [body, setBody] = useState('');
  const [files, setFiles] = useState<File[]>([]);
  const [fileError, setFileError] = useState('');
  const [listError, setListError] = useState('');
  const [detailError, setDetailError] = useState('');
  const [busy, setBusy] = useState(false);
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setList(null);
    setListError('');
    void request<Page>(`${endpoint}?page=${page}`, { signal: controller.signal })
      .then(result => { if (!controller.signal.aborted) setList(result); })
      .catch(error => { if (!controller.signal.aborted) setListError(message(error)); });
    return () => controller.abort();
  }, [page, request, revision]);

  useEffect(() => {
    setDetail(null);
    setEventTitle('');
    setDetailError('');
    if (selected == null) return;
    const controller = new AbortController();
    const options = { signal: controller.signal };
    void request<Detail>(`${endpoint}/${selected}`, options).then(result => {
      if (controller.signal.aborted) return;
      setDetail(result);
      void request<{ title: string }>(`/ticket/api/v1/event/select/id/${result.explanation.eventId}`, options)
        .then(event => { if (!controller.signal.aborted) setEventTitle(event.title); }).catch(() => {});
    }).catch(error => { if (!controller.signal.aborted) setDetailError(message(error)); });
    return () => controller.abort();
  }, [request, selected, revision]);

  function select(id: number) {
    if (id === selected) return;
    setBody('');
    setFiles([]);
    setFileError('');
    setSelected(id);
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!detail || !body.trim() || busy || fileError) return;
    setBusy(true);
    setDetailError('');
    const form = new FormData();
    const submission = JSON.stringify({ round: detail.explanation.currentRound, body: body.trim() });
    form.append('submission', new Blob([submission], { type: 'application/json' }));
    files.forEach(file => form.append('files', file));
    try {
      await request(`${endpoint}/${detail.explanation.id}/submissions`, { method: 'POST', body: form });
      setBody('');
      setFiles([]);
      setRevision(value => value + 1);
    } catch (error) {
      setDetailError(message(error));
    } finally {
      setBusy(false);
    }
  }

  async function download(file: Attachment) {
    try {
      const content = await request<Blob>(`${endpoint}/${selected}/attachments/${file.id}`, {}, 'blob');
      const url = URL.createObjectURL(content);
      const link = document.createElement('a');
      link.href = url;
      link.download = file.originalName;
      link.click();
      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (error) {
      setDetailError(message(error));
    }
  }

  const canSubmit = detail && ['EXPLANATION_REQUESTED', 'REEXPLANATION_REQUESTED'].includes(detail.explanation.status);
  return <section className="my-ticket-section my-explanations">
    <div className="my-ticket-section-header"><h2>소명 내역</h2></div>
    {listError ? <p role="alert">{listError} <button type="button" onClick={() => setRevision(value => value + 1)}>다시 조회</button></p>
      : !list ? <p className="my-ticket-state" role="status">소명 내역을 불러오는 중입니다.</p>
      : list.content.length === 0 ? <p className="my-ticket-state">요청받은 소명 건이 없습니다.</p>
      : <ul className="my-explanation-list">{list.content.map(item => <li key={item.id}>
        <button type="button" disabled={busy} aria-current={item.id === selected ? 'true' : undefined} onClick={() => select(item.id)}>
          <strong>{reasons[item.detectionType] ?? '티켓팅 이상 활동'}</strong>
          <span>회차 {item.eventId} · {date(item.detectedAt)} · {statuses[item.status] ?? item.status}</span>
        </button>
      </li>)}</ul>}
    {list && list.page.totalPages > 1 && <nav className="my-explanation-actions" aria-label="소명 목록 페이지">
      <button type="button" disabled={page === 0} onClick={() => setPage(value => value - 1)}>이전</button>
      <span>{page + 1} / {list.page.totalPages}</span>
      <button type="button" disabled={page + 1 >= list.page.totalPages} onClick={() => setPage(value => value + 1)}>다음</button>
    </nav>}
    {detailError && <p role="alert">{detailError} <button type="button" onClick={() => setRevision(value => value + 1)}>다시 조회</button></p>}
    {selected != null && !detail && !detailError && <p role="status">소명 상세를 불러오는 중입니다.</p>}
    {detail && <article className="my-explanation-detail">
      <h3>{eventTitle || `공연 회차 ${detail.explanation.eventId}`}</h3>
      <p>{reasons[detail.explanation.detectionType]} · {statuses[detail.explanation.status]}</p>
      <ol className="my-explanation-history">{detail.history.map((entry, index) => <li key={index}>
        <strong>{actions[entry.action]}</strong> · {date(entry.createdAt)}
        {entry.note && <p>{entry.note}</p>}
      </li>)}</ol>
      {detail.submissions.map(item => <section key={item.id} className="my-explanation-submission">
        <h4>{item.round}차 제출 · {date(item.submittedAt)}</h4><p>{item.body}</p>
        {item.attachments.map(file => <button key={file.id} type="button" onClick={() => void download(file)}>{file.originalName} 다운로드</button>)}
      </section>)}
      {canSubmit && <form className="my-explanation-form" onSubmit={submit}>
        <label>소명 내용<textarea required rows={6} maxLength={5000} value={body} onChange={event => setBody(event.target.value)} /></label>
        <label>스크린샷 첨부 (선택)
          <input type="file" accept="image/png,image/jpeg" multiple onChange={event => {
            const selectedFiles = Array.from(event.target.files ?? []);
            const invalid = selectedFiles.length > 3 || selectedFiles.some(file => file.size > 3 * 1024 * 1024);
            setFileError(invalid ? '스크린샷은 각 3MB 이하로 최대 3장 첨부할 수 있습니다.' : '');
            setFiles(invalid ? [] : selectedFiles);
          }} />
        </label>
        {fileError && <p role="alert">{fileError}</p>}
        <button type="submit" disabled={busy || !body.trim() || Boolean(fileError)}>{busy ? '제출 중' : '소명 제출'}</button>
      </form>}
    </article>}
  </section>;
}
