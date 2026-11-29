import { useEffect, useState } from 'react';
import { adminFetch } from './api';

export type CancellationTarget = { reservationId: number; selectedBy: string; selectedAt: string };

type Candidate = {
  reservationId: number;
  orderId: string | null;
  eventTitle: string | null;
  reservedDate: string | null;
  ticketCount: number;
  status: string | null;
  selectable: boolean;
};
type Page = { content: Candidate[]; page: { totalPages: number } };
type Failure = { message: string; needsReload?: boolean };

const statuses: Record<string, string> = {
  PENDING_PAYMENT: '결제 대기', PAID: '결제 완료', PARTIALLY_CANCELLED: '부분 취소',
  CANCELLED: '취소 완료', EXPIRED: '만료',
};
const errors: Record<number, string> = {
  400: '소명 건과 같은 사용자·공연 회차의 예매를 선택해주세요.',
  404: '예매 또는 공연 회차를 찾을 수 없습니다.',
  409: '저장된 대상 또는 예매 상태가 변경되었습니다. 다시 조회해주세요.',
  502: '예매 정보를 확인할 수 없습니다. 잠시 후 다시 시도해주세요.',
  503: '예매 서비스에 연결할 수 없습니다. 잠시 후 다시 시도해주세요.',
};
const dateTime = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul', dateStyle: 'medium', timeStyle: 'medium', hourCycle: 'h23',
});
const errorText = (response: Response, fallback: string) => errors[response.status] ?? fallback;

export default function CancellationReservationPicker({ caseId, target, onSelected, onReload }: {
  caseId: number; target: CancellationTarget | null; onSelected: (value: CancellationTarget) => void; onReload: () => void;
}) {
  const path = `/audit/api/v1/manage/ticketing-explanations/${caseId}`;

  const [page, setPage] = useState(0);
  const [revision, setRevision] = useState(0);
  const [list, setList] = useState<Page | null>(null);
  const [choice, setChoice] = useState<number | null>(null);
  const [listError, setListError] = useState('');

  const [saveError, setSaveError] = useState<Failure | null>(null);
  const [saving, setSaving] = useState(false);
  const [saved, setSaved] = useState(false);

  const current = choice ?? target?.reservationId;

  useEffect(() => {
    const controller = new AbortController();
    setList(null);
    setListError('');

    void adminFetch(`${path}/reservation-candidates?page=${page}`, { signal: controller.signal })
      .then(async response => {
        if (!response.ok) throw new Error(errorText(response, '예매 후보를 불러오지 못했습니다.'));

        const result = await response.json() as Page;
        if (!controller.signal.aborted) setList(result);
      })
      .catch(failure => {
        if (!controller.signal.aborted) setListError(failure instanceof Error ? failure.message : '예매 후보를 불러오지 못했습니다.');
      });

    return () => controller.abort();
  }, [path, page, revision]);

  async function saveTarget() {
    if (choice == null || choice === target?.reservationId || saving || saveError?.needsReload) return;

    setSaving(true);
    setSaveError(null);
    setSaved(false);

    try {
      const response = await adminFetch(`${path}/cancellation-target`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ reservationId: choice, expectedReservationId: target?.reservationId ?? null }),
      });

      if (!response.ok) {
        setSaveError({ message: errorText(response, '취소 대상을 저장하지 못했습니다.'), needsReload: response.status === 409 });
        return;
      }

      onSelected(await response.json() as CancellationTarget);
      setChoice(null);
      setSaved(true);
    } catch {
      setSaveError({ message: '취소 대상을 저장하지 못했습니다. 다시 시도해주세요.' });
    } finally {
      setSaving(false);
    }
  }

  return <section className="explanation-reservation-picker" aria-labelledby="explanation-reservation-title">
    <h4 id="explanation-reservation-title">취소 대상 예매</h4>
    {target && <div className="explanation-reservation-target">
      <strong>지정된 예매 #{target.reservationId}</strong>
      <span>{target.selectedBy} · {dateTime.format(new Date(target.selectedAt))}</span>
    </div>}
    {listError ? <p className="detection-error" role="alert">{listError}{' '}
      <button type="button" onClick={() => setRevision(value => value + 1)}>다시 조회</button></p>
      : !list ? <p role="status" className="explanation-muted">예매 후보를 불러오는 중입니다.</p>
      : list.content.length === 0 ? <p className="explanation-muted">같은 사용자와 공연 회차에 해당하는 예매가 없습니다.</p>
      : <fieldset disabled={saving || saveError?.needsReload}>
        <legend>같은 사용자·공연 회차의 예매 후보</legend>
        <div className="explanation-reservation-table-wrap">
          <table className="explanation-reservation-table">
            <thead><tr>
              <th scope="col">선택</th><th scope="col">예매 번호</th><th scope="col">예매 시각</th>
              <th scope="col">티켓</th><th scope="col">상태</th>
            </tr></thead>
            <tbody>{list.content.map(item => <tr key={item.reservationId} className={current === item.reservationId ? 'is-selected' : ''}>
              <td><input type="radio" name={`cancellation-target-${caseId}`} checked={current === item.reservationId}
                disabled={!item.selectable} aria-label={`예매 ${item.reservationId} 취소 대상으로 선택`}
                onChange={() => { setChoice(item.reservationId); setSaveError(null); setSaved(false); }} /></td>
              <td><strong>#{item.reservationId}</strong>{item.orderId && <small>{item.orderId}</small>}</td>
              <td>{item.reservedDate ?? '—'}</td>
              <td>{item.ticketCount}매</td>
              <td>{item.status ? statuses[item.status] ?? item.status : '—'}{!item.selectable && <small>선택 불가</small>}</td>
            </tr>)}</tbody>
          </table>
        </div>
        {list.page.totalPages > 1 && <nav className="explanation-actions" aria-label="예매 후보 페이지">
          <button type="button" disabled={page === 0} onClick={() => setPage(value => value - 1)}>이전</button>
          <span>{page + 1} / {list.page.totalPages}</span>
          <button type="button" disabled={page + 1 >= list.page.totalPages} onClick={() => setPage(value => value + 1)}>다음</button>
        </nav>}
      </fieldset>}
    <div className="explanation-reservation-actions explanation-actions">
      {saved && <span role="status">취소 대상을 저장했습니다.</span>}
      {saveError && <span className="detection-error" role="alert">{saveError.message}</span>}
      {saveError?.needsReload && <button type="button" onClick={onReload}>다시 조회</button>}
      <button type="button" className="detection-primary" disabled={!list || choice == null || choice === target?.reservationId
        || saving || saveError?.needsReload} onClick={() => void saveTarget()}>{saving ? '저장 중' : '취소 대상 저장'}</button>
    </div>
  </section>;
}
