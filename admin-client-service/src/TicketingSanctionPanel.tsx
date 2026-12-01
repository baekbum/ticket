import { useEffect, useState, type FormEvent } from 'react';
import { adminFetch } from './api';

type Preview = { reservationId: number; reservationStatus: string; refundAccountRequired: boolean };

export type SanctionResult = {
  reservationId: number;
  cancellationRequestedBy: string;
  cancellationRequestedAt: string;
  cancellationCompletedAt: string | null;
  cancellationFailure: string | null;
};

const statuses: Record<string, string> = {
  PENDING_PAYMENT: '입금 대기', PAID: '결제 완료', PARTIALLY_CANCELLED: '부분 취소', CANCELLED: '전체 취소', EXPIRED: '만료',
};
type Refund = {
  status: 'ACCOUNT_REQUIRED' | 'READY' | 'CONFIRMATION_REQUIRED' | 'FAILED' | 'COMPLETED';
  refundAmount: number;
  bank: string | null;
  accountNumberMasked: string | null;
  failureReason: string | null;
};
const refundLabels: Record<Refund['status'], string> = {
  ACCOUNT_REQUIRED: '환불 계좌 입력 대기', READY: '관리자 확인 대기', CONFIRMATION_REQUIRED: '환불 결과 확인 필요',
  FAILED: '환불 실패', COMPLETED: '환불 완료',
};
const dateTime = new Intl.DateTimeFormat('ko-KR', { timeZone: 'Asia/Seoul', dateStyle: 'medium', timeStyle: 'short' });
const date = (value: string) => dateTime.format(new Date(value));

function stepStatus(busy: boolean, completedAt?: string | null, requestedAt?: string | null, failure?: string | null) {
  if (busy) return '진행 중';
  if (completedAt) return `완료 · ${date(completedAt)}`;
  if (failure) return '실패';
  return requestedAt ? '처리 확인 필요' : '미실행';
}

export default function TicketingSanctionPanel({ caseId, reservationId, result, onBack, onResult, onBusy, onReload }: {
  caseId: number;
  reservationId: number;
  result: SanctionResult | null;
  onBack?: () => void;
  onResult: (result: SanctionResult) => void;
  onBusy: (busy: boolean) => void;
  onReload: () => void;
}) {
  const path = `/audit/api/v1/manage/ticketing-explanations/${caseId}`;
  const [preview, setPreview] = useState<Preview | null>(null);
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);

  const refundPath = `/ticket/api/v1/manage/reservation/${reservationId}/sanction-refunds/${caseId}`;
  const [refund, setRefund] = useState<Refund | null>(null);
  const [refundError, setRefundError] = useState('');
  const [refundBusy, setRefundBusy] = useState(false);
  const [refundRevision, setRefundRevision] = useState(0);
  const [refundLoading, setRefundLoading] = useState(false);
  const [refundRefreshed, setRefundRefreshed] = useState(false);
  const [confirming, setConfirming] = useState(Boolean(onBack));
  const [busy, setBusy] = useState(false);

  const cancelled = Boolean(result?.cancellationCompletedAt);
  const alreadyCancelled = !result && preview?.reservationStatus === 'CANCELLED';
  const cancellationConfirmed = cancelled || alreadyCancelled;
  const refundAccountRequired = !cancelled && Boolean(preview?.refundAccountRequired);
  const canCancel = !busy && !cancellationConfirmed && Boolean(preview && preview.reservationStatus !== 'EXPIRED');
  useEffect(() => {
    if (cancelled) return;

    const controller = new AbortController();
    setPreview(null);

    void adminFetch(`${path}/sanction-preview`, { signal: controller.signal }).then(async response => {
      if (!response.ok) throw new Error('선택한 예매 상태를 확인할 수 없습니다.');

      const next = await response.json() as Preview;
      if (next.reservationId !== reservationId) throw new Error('취소 대상 예매가 변경되었습니다. 상세를 다시 조회해주세요.');
      if (!controller.signal.aborted) setPreview(next);
    }).catch(failure => {
      if (!controller.signal.aborted) setError(failure instanceof Error ? failure.message : '예매 상태 조회에 실패했습니다.');
    });

    return () => controller.abort();
  }, [cancelled, path, reservationId, revision]);

  useEffect(() => {
    if (!result) return;
    const controller = new AbortController();
    setRefundError('');
    setRefundLoading(true);
    setRefundRefreshed(false);
    void adminFetch(refundPath, { signal: controller.signal }).then(async response => {
      if (response.status === 404 && refundRevision === 0) return;
      if (!response.ok) throw new Error('환불 상태를 조회할 수 없습니다.');
      const next = await response.json() as Refund;
      if (!controller.signal.aborted) {
        setRefund(next);
        setRefundRefreshed(refundRevision > 0);
      }
    }).catch(() => {
      if (!controller.signal.aborted) setRefundError('환불 상태를 조회할 수 없습니다.');
    }).finally(() => {
      if (!controller.signal.aborted) setRefundLoading(false);
    });
    return () => controller.abort();
  }, [refundPath, result, refundRevision]);

  async function executeRefund() {
    if (!refund || refundBusy || refundLoading || refund.status === 'ACCOUNT_REQUIRED' || refund.status === 'COMPLETED') return;
    setRefundBusy(true);
    onBusy(true);
    setRefundError('');
    setRefundRefreshed(false);
    try {
      const response = await adminFetch(`${refundPath}/execute`, { method: 'POST' });
      if (!response.ok) throw new Error('환불 결과를 확인할 수 없습니다.');
      setRefund(await response.json() as Refund);
    } catch {
      setRefundError('환불 요청의 응답을 확인할 수 없습니다. 상태를 다시 조회해주세요.');
    } finally {
      setRefundBusy(false);
      onBusy(false);
    }
  }

  function reviewCancellation(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!canCancel) return;

    setError('');
    setConfirming(true);
  }

  async function executeCancellation() {
    if (!canCancel) return;

    setBusy(true);
    onBusy(true);
    setError('');

    const request = { reservationId };

    try {
      const response = await adminFetch(`${path}/reservation-cancellation`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(request),
      });

      if (!response.ok) throw new Error(response.status === 409
        ? '제재가 진행 중이거나 소명 상태가 변경되었습니다. 상세를 다시 조회해주세요.'
        : '제재 실행 결과를 확인할 수 없습니다. 상세를 다시 조회해주세요.');

      const next = await response.json() as SanctionResult;
      onResult(next);

      if (!next.cancellationCompletedAt) setRevision(value => value + 1);
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : '제재 실행 결과를 확인할 수 없습니다.');
    } finally {
      setConfirming(false);
      setBusy(false);
      onBusy(false);
    }
  }

  return <section className="explanation-reservation-picker explanation-sanction" aria-labelledby="explanation-sanction-title">
    <h4 id="explanation-sanction-title">예매 #{reservationId} 취소·환불</h4>
    {error && <p className="detection-error" role="alert">{error}{' '}
      <button type="button" onClick={onReload} disabled={busy}>상세 다시 조회</button>
    </p>}
    <section className="explanation-sanction-step explanation-sanction-cancellation" aria-labelledby="explanation-cancellation-title">
      <header>
        <h5 id="explanation-cancellation-title">예매 취소</h5>
        <span role="status" className={cancellationConfirmed ? 'explanation-sanction-complete' : 'explanation-muted'}>
          {alreadyCancelled ? '취소 완료 확인' : stepStatus(busy, result?.cancellationCompletedAt, result?.cancellationRequestedAt, result?.cancellationFailure)}
        </span>
      </header>
      {result && <p className="explanation-muted">요청 · {result.cancellationRequestedBy} · {date(result.cancellationRequestedAt)}</p>}
      {result?.cancellationFailure && <p className="detection-error" role="alert">{result.cancellationFailure}</p>}
      {!cancelled && (preview ? <p className="explanation-muted">
        예매 상태 · {statuses[preview.reservationStatus] ?? preview.reservationStatus}
        {preview.reservationStatus === 'EXPIRED' && ' · 만료된 예매는 취소할 수 없습니다.'}
      </p> : !error && <p role="status" className="explanation-muted">예매 상태를 확인하는 중입니다.</p>)}
      {!confirming && !cancellationConfirmed && <form className="explanation-actions explanation-actions-end" onSubmit={reviewCancellation}>
        <button type="submit" disabled={!canCancel}>{result || error ? '티켓 취소 다시 시도' : '티켓 취소'}</button>
      </form>}
      {confirming && <div className="explanation-sanction-confirm">
        {preview && (canCancel || busy) && <p>{refundAccountRequired
          ? '티켓을 먼저 취소합니다. 사용자가 환불 계좌를 입력하면 환불할 수 있습니다.'
          : '선택한 예매를 취소합니다. 결제된 카드 예매는 환불도 진행합니다.'}</p>}
        <div className="explanation-actions explanation-actions-end">
          <button type="button" autoFocus disabled={busy} onClick={() => onBack ? onBack() : setConfirming(false)}>돌아가기</button>
          <button type="button" className="detection-primary" disabled={!canCancel} onClick={() => void executeCancellation()}>
            예매 취소 확정
          </button>
        </div>
      </div>}
    </section>
    {(refund || refundError) && <section className="explanation-sanction-step explanation-sanction-refund" aria-labelledby="explanation-refund-title">
      <header>
        <h5 id="explanation-refund-title">환불</h5>
        <span role="status">{refundBusy ? '환불 처리 중' : refund && refundLabels[refund.status]}</span>
      </header>
      {refund && <p>환불 금액 · {refund.refundAmount.toLocaleString('ko-KR')}원</p>}
      {refund?.accountNumberMasked && <p className="explanation-muted">제출 계좌 · {refund.bank} {refund.accountNumberMasked}</p>}
      {refund?.failureReason && <p className="explanation-muted">{refund.failureReason}</p>}
      {refundError && <p className="detection-error" role="alert">{refundError}</p>}
      {refund?.status !== 'COMPLETED' && <div className="explanation-actions explanation-actions-end">
        {refundRefreshed && <span className="explanation-muted" role="status">환불 상태를 확인했습니다.</span>}
        {refund?.status === 'ACCOUNT_REQUIRED' && <button type="button" onClick={() => {
          const clientOrigin = import.meta.env.VITE_TICKSY_URL
            || (import.meta.env.DEV ? 'http://localhost:3000' : window.location.origin);
          const url = new URL('/', clientOrigin);
          url.search = new URLSearchParams({ page: 'myTicket', explanationId: String(caseId) }).toString();
          void navigator.clipboard.writeText(url.href).catch(() => setRefundError('안내 링크를 복사할 수 없습니다.'));
        }}>환불 안내 링크 복사</button>}
        <button type="button" disabled={refundBusy || refundLoading} onClick={() => setRefundRevision(value => value + 1)}>
          {refundLoading ? '조회 중…' : '환불 상태 새로고침'}
        </button>
        {refund && refund.status !== 'ACCOUNT_REQUIRED' &&
          <button type="button" className="detection-primary" disabled={refundBusy || refundLoading || Boolean(refundError)}
            onClick={() => void executeRefund()}>{refund.status === 'READY' ? '환불 실행' : '같은 환불 요청 다시 확인'}</button>}
      </div>}
    </section>}
  </section>;
}
