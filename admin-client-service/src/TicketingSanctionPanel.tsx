import { useEffect, useState, type FormEvent } from 'react';
import { adminFetch } from './api';

type Action = 'CANCEL_RESERVATION' | 'CANCEL_AND_SUSPEND';
type Preview = { reservationId: number; reservationStatus: string; refundAccountRequired: boolean };

export type SanctionResult = {
  reservationId: number;
  action: Action;
  suspendUntil: string | null;
  requestedBy: string;
  requestedAt: string;
  cancellationCompletedAt: string | null;
  suspensionCompletedAt: string | null;
  lastFailure: string | null;
};

const actions: Record<Action, string> = {
  CANCEL_RESERVATION: '예매 취소',
  CANCEL_AND_SUSPEND: '예매 취소 + 계정 정지',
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

  const [selection, setSelection] = useState<Action>('CANCEL_RESERVATION');
  const [until, setUntil] = useState('');
  const [unlimited, setUnlimited] = useState(false);
  const [bankCompany, setBankCompany] = useState('');
  const [accountNumber, setAccountNumber] = useState('');
  const [accountHolder, setAccountHolder] = useState('');
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);

  const cancelled = Boolean(result?.cancellationCompletedAt);
  const action = result?.action ?? selection;
  const suspendUntil = result ? result.suspendUntil : action === 'CANCEL_AND_SUSPEND' && !unlimited ? until || null : null;
  const complete = cancelled && (action === 'CANCEL_RESERVATION' || Boolean(result?.suspensionCompletedAt));
  const refundAccountRequired = !cancelled && Boolean(preview?.refundAccountRequired);
  const canExecute = !busy && !complete && (cancelled || (preview && preview.reservationStatus !== 'EXPIRED'));
  const pendingSuspension = cancelled && !complete;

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

  function review(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!canExecute) return;

    if (refundAccountRequired && (!accountNumber.trim() || !accountHolder.trim())) {
      setError('환불 계좌번호와 예금주를 입력해주세요.');
      return;
    }

    setError('');
    setConfirming(true);
  }

  async function execute() {
    if (!canExecute) return;

    setBusy(true);
    onBusy(true);
    setError('');

    try {
      const response = await adminFetch(`${path}/sanction`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          reservationId,
          action,
          suspendUntil,
          refundAccount: refundAccountRequired ? {
            bankCompany, accountNumber: accountNumber.trim(), accountHolder: accountHolder.trim(),
          } : null,
        }),
      });

      if (!response.ok) throw new Error(response.status === 409
        ? '제재가 진행 중이거나 소명 상태가 변경되었습니다. 상세를 다시 조회해주세요.'
        : '제재 실행 결과를 확인할 수 없습니다. 상세를 다시 조회해주세요.');

      const next = await response.json() as SanctionResult;
      onResult(next);

      if (next.cancellationCompletedAt) {
        setBankCompany('');
        setAccountNumber('');
        setAccountHolder('');
      } else {
        setRevision(value => value + 1);
      }
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : '제재 실행 결과를 확인할 수 없습니다.');
    } finally {
      setConfirming(false);
      setBusy(false);
      onBusy(false);
    }
  }

  return <section className="explanation-reservation-picker explanation-sanction" aria-labelledby="explanation-sanction-title">
    <h4 id="explanation-sanction-title">제재 실행 · 예매 #{reservationId}</h4>
    {result && <dl className="explanation-sanction-result">
      <dt>요청</dt><dd>{actions[result.action]} · {result.requestedBy} · {date(result.requestedAt)}</dd>
      <dt>예매 취소</dt><dd>{result.cancellationCompletedAt ? `완료 · ${date(result.cancellationCompletedAt)}` : '미완료'}</dd>
      {result.action === 'CANCEL_AND_SUSPEND' && <>
        <dt>계정 정지</dt><dd>{result.suspensionCompletedAt ? `완료 · ${date(result.suspensionCompletedAt)}` : '미완료'}</dd>
        <dt>요청한 정지 기간</dt><dd>{result.suspendUntil ? `${result.suspendUntil}까지` : '무기한'}</dd>
      </>}
    </dl>}
    {result?.lastFailure && <p className="detection-error" role="alert">{result.lastFailure}</p>}
    {error && <p className="detection-error" role="alert">{error}{' '}
      <button type="button" onClick={onReload} disabled={busy}>상세 다시 조회</button>
    </p>}
    {!complete && !cancelled && (preview ? <p className="explanation-muted">
      예매 상태 · {statuses[preview.reservationStatus] ?? preview.reservationStatus}
      {preview.reservationStatus === 'EXPIRED' && ' · 만료된 예매는 취소할 수 없습니다.'}
    </p> : !error && <p role="status" className="explanation-muted">예매 상태를 확인하는 중입니다.</p>)}
    {!complete && <form onSubmit={review}>
      <fieldset disabled={busy || confirming}>
        {!result && <>
          <label className="explanation-field">제재 방식<select value={selection} onChange={event => setSelection(event.target.value as Action)}>
            {Object.entries(actions).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select></label>
          {action === 'CANCEL_AND_SUSPEND' && <>
            <label className="explanation-field">정지 종료일 (KST)
              <input type="date" value={until} min={today()} required={!unlimited} disabled={unlimited} onChange={event => setUntil(event.target.value)} />
            </label>
            <label><input type="checkbox" checked={unlimited} onChange={event => setUnlimited(event.target.checked)} /> 무기한 정지</label>
          </>}
        </>}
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
        {!confirming && <div className="explanation-actions explanation-actions-end">
          <button type="submit" disabled={!canExecute}>{pendingSuspension ? '계정 정지 다시 시도' : result ? '취소·환불 다시 시도' : '제재 내용 확인'}</button>
        </div>}
      </fieldset>
      {confirming && <div className="explanation-sanction-confirm">
        <p>예매 #{reservationId} · {pendingSuspension ? '계정 정지' : actions[action]}
          {action === 'CANCEL_AND_SUSPEND' && ` (${suspendUntil ? `${suspendUntil}까지` : '무기한 정지'})`}
        </p>
        <div className="explanation-actions explanation-actions-end">
          <button type="button" disabled={busy} onClick={() => setConfirming(false)}>돌아가기</button>
          <button type="button" className="detection-primary" disabled={!canExecute} onClick={() => void execute()}>
            {busy ? '제재 처리 중' : '실행 확정'}
          </button>
        </div>
      </div>}
      {busy && <p role="status" className="explanation-muted">취소·환불 및 제재 결과를 확인하고 있습니다.</p>}
    </form>}
    {complete && <p role="status" className="explanation-sanction-complete">제재 처리가 완료되었습니다.</p>}
  </section>;
}
