import { useEffect, useState, type FormEvent } from 'react';
import { adminFetch } from './api';

type Step = 'reservation-cancellation' | 'account-suspension';
type Preview = { reservationId: number; reservationStatus: string; refundAccountRequired: boolean };

export type SanctionResult = {
  reservationId: number;
  cancellationRequestedBy: string;
  cancellationRequestedAt: string;
  cancellationCompletedAt: string | null;
  cancellationFailure: string | null;
  suspendUntil: string | null;
  suspensionRequestedBy: string | null;
  suspensionRequestedAt: string | null;
  suspensionCompletedAt: string | null;
  suspensionFailure: string | null;
};

const statuses: Record<string, string> = {
  PENDING_PAYMENT: '입금 대기', PAID: '결제 완료', PARTIALLY_CANCELLED: '부분 취소', CANCELLED: '전체 취소', EXPIRED: '만료',
};
const banks: Record<string, string> = {
  KB: 'KB국민은행', SHINHAN: '신한은행', WOORI: '우리은행', HANA: '하나은행', NH: 'NH농협은행',
  IBK: 'IBK기업은행', KAKAO: '카카오뱅크', TOSS: '토스뱅크', BUSAN: '부산은행',
};
const dateTime = new Intl.DateTimeFormat('ko-KR', { timeZone: 'Asia/Seoul', dateStyle: 'medium', timeStyle: 'short' });
const today = () => new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date());
const date = (value: string) => dateTime.format(new Date(value));

function stepStatus(busy: boolean, completedAt?: string | null, requestedAt?: string | null, failure?: string | null) {
  if (busy) return '진행 중';
  if (completedAt) return `완료 · ${date(completedAt)}`;
  if (failure) return '실패';
  return requestedAt ? '처리 확인 필요' : '미실행';
}

export default function TicketingSanctionPanel({ caseId, reservationId, result, onResult, onBusy, onReload }: {
  caseId: number;
  reservationId: number;
  result: SanctionResult | null;
  onResult: (result: SanctionResult) => void;
  onBusy: (busy: boolean) => void;
  onReload: () => void;
}) {
  const path = `/audit/api/v1/manage/ticketing-explanations/${caseId}`;
  const [preview, setPreview] = useState<Preview | null>(null);
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);

  const [until, setUntil] = useState(result?.suspendUntil ?? '');
  const [unlimited, setUnlimited] = useState(false);
  const [bankCompany, setBankCompany] = useState('');
  const [accountNumber, setAccountNumber] = useState('');
  const [accountHolder, setAccountHolder] = useState('');
  const [confirming, setConfirming] = useState<Step | null>(null);
  const [busy, setBusy] = useState<Step | null>(null);

  const cancelled = Boolean(result?.cancellationCompletedAt);
  const suspensionRequested = Boolean(result?.suspensionRequestedAt);
  const suspended = Boolean(result?.suspensionCompletedAt);
  const suspendUntil = suspensionRequested ? result?.suspendUntil : unlimited ? null : until || null;
  const refundAccountRequired = !cancelled && Boolean(preview?.refundAccountRequired);
  const canCancel = !busy && !cancelled && Boolean(preview && preview.reservationStatus !== 'EXPIRED');
  const canSuspend = !busy && cancelled && !suspended;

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

  function reviewCancellation(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!canCancel) return;

    if (refundAccountRequired && (!accountNumber.trim() || !accountHolder.trim())) {
      setError('환불 계좌번호와 예금주를 입력해주세요.');
      return;
    }

    setError('');
    setConfirming('reservation-cancellation');
  }

  function reviewSuspension(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!canSuspend) return;

    setError('');
    setConfirming('account-suspension');
  }

  async function execute(step: Step) {
    const isCancellation = step === 'reservation-cancellation';
    if (isCancellation ? !canCancel : !canSuspend) return;

    setBusy(step);
    onBusy(true);
    setError('');

    const request = isCancellation ? {
      reservationId,
      refundAccount: refundAccountRequired ? {
        bankCompany, accountNumber: accountNumber.trim(), accountHolder: accountHolder.trim(),
      } : null,
    } : { suspendUntil };

    try {
      const response = await adminFetch(`${path}/${step}`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(request),
      });

      if (!response.ok) throw new Error(response.status === 409
        ? '제재가 진행 중이거나 소명 상태가 변경되었습니다. 상세를 다시 조회해주세요.'
        : '제재 실행 결과를 확인할 수 없습니다. 상세를 다시 조회해주세요.');

      const next = await response.json() as SanctionResult;
      onResult(next);

      if (isCancellation && next.cancellationCompletedAt) {
        setBankCompany('');
        setAccountNumber('');
        setAccountHolder('');
      } else if (isCancellation) {
        setRevision(value => value + 1);
      }
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : '제재 실행 결과를 확인할 수 없습니다.');
    } finally {
      setConfirming(null);
      setBusy(null);
      onBusy(false);
    }
  }

  return <section className="explanation-reservation-picker explanation-sanction" aria-labelledby="explanation-sanction-title">
    <h4 id="explanation-sanction-title">제재 실행 · 예매 #{reservationId}</h4>
    {error && <p className="detection-error" role="alert">{error}{' '}
      <button type="button" onClick={onReload} disabled={busy !== null}>상세 다시 조회</button>
    </p>}
    <section className="explanation-sanction-step" aria-labelledby="explanation-cancellation-title">
      <header>
        <h5 id="explanation-cancellation-title">예매 취소</h5>
        <span role="status" className={cancelled ? 'explanation-sanction-complete' : 'explanation-muted'}>
          {stepStatus(busy === 'reservation-cancellation', result?.cancellationCompletedAt, result?.cancellationRequestedAt, result?.cancellationFailure)}
        </span>
      </header>
      {result && <p className="explanation-muted">요청 · {result.cancellationRequestedBy} · {date(result.cancellationRequestedAt)}</p>}
      {result?.cancellationFailure && <p className="detection-error" role="alert">{result.cancellationFailure}</p>}
      {!cancelled && (preview ? <p className="explanation-muted">
        예매 상태 · {statuses[preview.reservationStatus] ?? preview.reservationStatus}
        {preview.reservationStatus === 'EXPIRED' && ' · 만료된 예매는 취소할 수 없습니다.'}
      </p> : !error && <p role="status" className="explanation-muted">예매 상태를 확인하는 중입니다.</p>)}
      {!cancelled && <form onSubmit={reviewCancellation}>
        <fieldset disabled={busy !== null || confirming !== null}>
          {refundAccountRequired && <div className="explanation-sanction-account">
            <label className="explanation-field">환불 은행<select required value={bankCompany} onChange={event => setBankCompany(event.target.value)}>
              <option value="">선택</option>
              {Object.entries(banks).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select></label>
            <label className="explanation-field">환불 계좌번호
              <input required maxLength={50} inputMode="numeric" autoComplete="off" value={accountNumber} onChange={event => setAccountNumber(event.target.value)} />
            </label>
            <label className="explanation-field">예금주
              <input required maxLength={50} autoComplete="off" value={accountHolder} onChange={event => setAccountHolder(event.target.value)} />
            </label>
          </div>}
          {confirming !== 'reservation-cancellation' && <div className="explanation-actions explanation-actions-end">
            <button type="submit" disabled={!canCancel}>{result ? '취소·환불 다시 시도' : '예매 취소'}</button>
          </div>}
        </fieldset>
        {confirming === 'reservation-cancellation' && <div className="explanation-sanction-confirm">
          <p>예매 #{reservationId}의 취소 또는 환불을 진행합니다.</p>
          <div className="explanation-actions explanation-actions-end">
            <button type="button" disabled={busy !== null} onClick={() => setConfirming(null)}>돌아가기</button>
            <button type="button" className="detection-primary" disabled={!canCancel} onClick={() => void execute('reservation-cancellation')}>
              예매 취소 확정
            </button>
          </div>
        </div>}
      </form>}
    </section>
    <section className="explanation-sanction-step" aria-labelledby="explanation-suspension-title">
      <header>
        <h5 id="explanation-suspension-title">계정 정지</h5>
        <span role="status" className={suspended ? 'explanation-sanction-complete' : 'explanation-muted'}>
          {stepStatus(busy === 'account-suspension', result?.suspensionCompletedAt, result?.suspensionRequestedAt, result?.suspensionFailure)}
        </span>
      </header>
      {result?.suspensionRequestedAt && <p className="explanation-muted">
        요청 · {result.suspensionRequestedBy} · {date(result.suspensionRequestedAt)} · {result.suspendUntil ? result.suspendUntil + '까지' : '무기한'}
      </p>}
      {result?.suspensionFailure && <p className="detection-error" role="alert">{result.suspensionFailure}</p>}
      {!cancelled && <p className="explanation-muted">예매 취소가 완료되면 계정을 정지할 수 있습니다.</p>}
      {!suspended && <form onSubmit={reviewSuspension}>
        <fieldset disabled={busy !== null || confirming !== null || !cancelled}>
          {cancelled && !suspensionRequested && <>
            <label className="explanation-field">정지 종료일 (KST)
              <input type="date" value={until} min={today()} required={!unlimited} disabled={unlimited} onChange={event => setUntil(event.target.value)} />
            </label>
            <label><input type="checkbox" checked={unlimited} onChange={event => setUnlimited(event.target.checked)} /> 무기한 정지</label>
          </>}
          {confirming !== 'account-suspension' && <div className="explanation-actions explanation-actions-end">
            <button type="submit" disabled={!canSuspend}>{suspensionRequested ? '계정 정지 다시 시도' : '계정 정지'}</button>
          </div>}
        </fieldset>
        {confirming === 'account-suspension' && <div className="explanation-sanction-confirm">
          <p>{suspendUntil ? suspendUntil + '까지 계정을 정지합니다.' : '계정을 무기한 정지합니다.'}</p>
          <div className="explanation-actions explanation-actions-end">
            <button type="button" disabled={busy !== null} onClick={() => setConfirming(null)}>돌아가기</button>
            <button type="button" className="detection-primary" disabled={!canSuspend} onClick={() => void execute('account-suspension')}>
              계정 정지 확정
            </button>
          </div>
        </div>}
      </form>}
    </section>
  </section>;
}
