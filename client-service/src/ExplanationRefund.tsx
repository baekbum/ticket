import { useEffect, useState, type FormEvent } from 'react';
import { ApiRequestError, type createAuthenticatedRequest } from './authenticatedRequest';

type Refund = {
  status: 'ACCOUNT_REQUIRED' | 'READY' | 'CONFIRMATION_REQUIRED' | 'FAILED' | 'COMPLETED';
  refundAmount: number;
  bank: string | null;
  accountNumberMasked: string | null;
};

const labels: Record<Refund['status'], string> = {
  ACCOUNT_REQUIRED: '환불 계좌 입력 대기',
  READY: '관리자 확인 대기',
  CONFIRMATION_REQUIRED: '환불 처리 결과 확인 중',
  FAILED: '환불 실패',
  COMPLETED: '환불 완료',
};
const banks: Record<string, string> = {
  KB: 'KB국민은행', SHINHAN: '신한은행', WOORI: '우리은행', HANA: '하나은행', NH: 'NH농협은행',
  IBK: 'IBK기업은행', KAKAO: '카카오뱅크', TOSS: '토스뱅크', BUSAN: '부산은행',
};

export default function ExplanationRefund({ caseId, reservationId, request, onBusy }: {
  caseId: number;
  reservationId: number;
  request: ReturnType<typeof createAuthenticatedRequest>;
  onBusy: (busy: boolean) => void;
}) {
  const path = `/ticket/api/v1/reservation/${reservationId}/sanction-refunds/${caseId}`;
  const [refund, setRefund] = useState<Refund | null>(null);
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);
  const [loading, setLoading] = useState(false);
  const [refreshed, setRefreshed] = useState(false);
  const [editing, setEditing] = useState(false);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    setError('');
    setLoading(true);
    setRefreshed(false);
    void request<Refund>(path, { signal: controller.signal }).then(result => {
      if (!controller.signal.aborted) {
        setRefund(result);
        setRefreshed(revision > 0);
      }
    }).catch(failure => {
      if (!controller.signal.aborted && (revision > 0 || !(failure instanceof ApiRequestError && failure.status === 404))) {
        setError('환불 상태를 조회할 수 없습니다.');
      }
    }).finally(() => {
      if (!controller.signal.aborted) setLoading(false);
    });
    return () => controller.abort();
  }, [path, request, revision]);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (saving || loading) return;
    const account = Object.fromEntries(new FormData(event.currentTarget));
    setSaving(true);
    onBusy(true);
    setError('');
    setRefreshed(false);
    try {
      const next = await request<Refund>(`${path}/account`, { method: 'PUT', body: JSON.stringify(account) });
      setRefund(next);
      setEditing(false);
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : '환불 계좌를 제출하지 못했습니다.');
    } finally {
      setSaving(false);
      onBusy(false);
    }
  }

  if (!refund && !error) return null;
  return <section className="my-explanation-refund" aria-labelledby="explanation-refund-heading">
    <header className="my-explanation-message-heading">
      <h4 id="explanation-refund-heading">예매 #{reservationId} 취소 · 환불</h4>
      {refund && <span role="status">{labels[refund.status]}</span>}
    </header>
    <div className="my-explanation-refund-summary">
      {refund && <p>부정 예매로 티켓이 취소되었습니다.</p>}
      {refund && <p>환불 금액 <strong>{refund.refundAmount.toLocaleString('ko-KR')}원</strong></p>}
      {refund?.accountNumberMasked && <p>제출 계좌 {banks[refund.bank ?? ''] ?? refund.bank} {refund.accountNumberMasked}</p>}
      {refund?.status === 'FAILED' && <p>환불이 완료되지 않았습니다. 고객센터를 통해 계좌와 처리 내역을 확인해주세요.</p>}
      {error && <p className="my-explanation-error" role="alert">{error}</p>}
    </div>
    {refund?.status === 'ACCOUNT_REQUIRED' && editing && <form className="my-explanation-form" onSubmit={submit}>
      <fieldset className="my-explanation-refund-fields" disabled={saving || loading}>
        <legend>환불 계좌 정보</legend>
        <label className="my-explanation-field">은행<select name="bankCompany" required defaultValue="">
          <option value="">선택</option>
          {Object.entries(banks).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select></label>
        <label className="my-explanation-field">계좌번호<input name="accountNumber" required maxLength={50} autoComplete="off" inputMode="numeric" /></label>
        <label className="my-explanation-field">예금주<input name="accountHolder" required maxLength={50} autoComplete="off" /></label>
        <div className="my-explanation-submit">
          <button className="my-explanation-primary" type="submit">{saving ? '제출 중…' : '환불 계좌 제출'}</button>
        </div>
      </fieldset>
    </form>}
    {refund?.status !== 'COMPLETED' && <div className="my-explanation-refund-actions">
      {refreshed && <span className="my-explanation-refund-feedback" role="status">환불 상태를 확인했습니다.</span>}
      {refund?.status === 'ACCOUNT_REQUIRED' && !editing &&
        <button className="my-explanation-primary" type="button" onClick={() => setEditing(true)}>환불 계좌 입력</button>}
      <button className="my-explanation-secondary" type="button" disabled={saving || loading} onClick={() => setRevision(value => value + 1)}>
        {loading ? '조회 중…' : '환불 상태 새로고침'}
      </button>
    </div>}
  </section>;
}
