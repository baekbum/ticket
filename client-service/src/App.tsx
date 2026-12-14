import MyTicketPage from './MyTicketPage';
import HeaderNotifications from './HeaderNotifications';
import SearchResultsPage from './SearchResultsPage';
import EventDescription from './EventDescription';
import { readSearch, type SearchQuery } from './searchQuery';
import { FormEvent, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import type { CSSProperties, KeyboardEvent as ReactKeyboardEvent, MouseEvent as ReactMouseEvent } from 'react';
import './App.css';
import './theme.css';
import { ActiveTokenExpiredError, ApiRequestError, SESSION_EXPIRED_EVENT, SessionExpiredError, clearAuthenticationStorage, createAuthenticatedRequest } from './authenticatedRequest';
import { bindBookingLogin, createWindowAuthentication, startLoginSession } from './bookingAuthentication';
import { useSessionExpiration } from './useSessionExpiration';
import CardPaymentDialog from './CardPaymentDialog';
import BookingCaptchaDialog, { type BookingCaptchaChallenge } from './BookingCaptchaDialog';
import { CARD_COMPANIES } from './cardPayment';
import type { CardApprovalResponse, CardCompany } from './cardPayment';
import CustomerServicePage from './CustomerServicePage';
import type { CustomerServiceTab, GuideTab } from './CustomerServicePage';
import { ticketAssetUrl } from './ticketAssetUrl';
import { sanitizeLayoutSvg } from './sanitizeLayoutSvg';

type Page =
  | 'search'
  | 'home'
  | 'login'
  | 'signup'
  | 'findId'
  | 'findPassword'
  | 'eventDetail'
  | 'concertList'
  | 'musicalPlayList'
  | 'fanclubFanmeetingList'
  | 'classicList'
  | 'exhibitionEventList'
  | 'myTicket'
  | 'customerService'
  | 'bookingWindow';
type FindIdMethod = 'phone' | 'email';
type HomeEventTab = 'festival' | 'openSoon' | 'weekly';
type ConcertSort = 'soonest' | 'latest';
type EventGenre = 'CONCERT' | 'MUSICAL_PLAY' | 'FANCLUB_FANMEETING' | 'CLASSIC' | 'EXHIBITION_EVENT';


type LoginForm = {
  userId: string;
  password: string;
};

type SignupForm = LoginForm & {
  passwordConfirm: string;
  name: string;
  phoneNumber: string;
  email: string;
  birthDate: string;
};

type TokenResponse = {
  accessToken: string;
  refreshToken: string;
};

type QueueEntryResponse = {
  eventId: number;
  status: 'READY' | 'WAITING' | 'SESSION_LIMIT_CONFIRM_REQUIRED' | string;
  rank: number | null;
  waitingCount: number | null;
  token: string;
  expiresInSeconds: number | null;
  estimatedEntryAt: string | null;
  activeTokenExpiresAt: string | null;
};

type CustomAlertState = {
  message: string;
  closeWindowOnConfirm?: boolean;
  returnToLoginOnDismiss?: boolean;
};

type FindUserIdResponse = {
  maskedUserId: string;
};

type FindPasswordResponse = {
  resetToken: string;
};

type TicketingEvent = {
  eventGroupCode: string;
  artistName: string;
  title: string;
  posterUrl: string;
  venue?: string;
  eventStartDate: string;
  eventEndDate: string;
};

type EventDetail = {
  eventGroupCode: string;
  artistName: string;
  title: string;
  description: string;
  venue: string;
  venueAddress: string;
  posterUrl: string;
  eventDateRange: string;
  saleStartAt: string;
  saleEndAt: string;
  runningMinutes: number;
  ageLimit: number;
  totalSeats: number;
  availableSeats: number;
  status: 'ON_SALE' | 'SALE_ENDED' | 'SOLD_OUT' | 'CLOSED' | 'CANCELLED';
  maxTicketsPerPerson: number;
  ticketLimitScope: 'PER_EVENT' | 'PER_GROUP';
  bookingStatus: 'ON_SALE' | 'OPEN_SOON' | 'CLOSED';
  bookingMessage: string;
  schedules: EventSchedule[];
};

type EventSchedule = {
  eventId: number;
  eventDateTime: string;
  availableSeats: number;
  status: 'ON_SALE' | 'SALE_ENDED' | 'SOLD_OUT' | 'CLOSED' | 'CANCELLED';
  seatPrices: EventSeatPrice[];
};

type EventSeatPrice = {
  areaName: string;
  grade: 'VIP' | 'R' | 'S' | 'A';
  price: number;
};

type AreaResponse = {
  areaId: number;
  eventId: number;
  eventTitle?: string;
  areaName: string;
  layoutKey: string;
  grade: EventSeatPrice['grade'];
  price: number;
  status: string;
};

type EventLayoutResponse = {
  layoutId: number;
  eventId: number;
  originalFileName: string;
  svgText: string;
};

type SeatResponse = {
  seatId: number;
  zone: string;
  seatRow: number;
  seatCol: number;
  seatName: string;
  grade: EventSeatPrice['grade'];
  price: number;
  status: 'AVAILABLE' | 'RESERVED' | 'LOCKED' | string;
  positionX?: number;
  positionY?: number;
  seatWidth?: number;
  seatHeight?: number;
  rotation?: number;
  eventId: number;
  areaId: number;
  areaName?: string;
};

type ReservationTicketResponse = {
  ticketId: number;
  seatId: number;
  zone: string;
  seatRow: number;
  seatCol: number;
  seatName: string;
  grade: string;
  price: number;
  status: string;
};

type SeatInfo = {
  id: number;
  zone: string;
  row: number;
  col: number;
};

type SeatOccupyResponse = {
  orderId: string;
  eventId: number;
  userId: string;
  seats: SeatInfo[];
  expiresAt: string;
};

type CheckoutPrepareResponse = {
  eventId: number;
  orderId: string;
  seats: SeatInfo[];
  idempotencyKey: string;
  prepared: boolean;
  preparedAt: string;
  expiresAt: string;
};

type CouponDiscountType = 'FIXED_AMOUNT' | 'PERCENT' | string;

type UserCouponResponse = {
  userCouponId: number;
  coupon: {
    couponId: number;
    name: string;
    code: string;
    discountType: CouponDiscountType;
    discountValue: number;
    maxDiscountAmount: number | null;
    minOrderAmount: number | null;
  };
  status: 'ISSUED' | 'USED' | 'EXPIRED' | string;
  expiresAt: string | null;
};

type CouponAvailabilityResponse = {
  available: boolean;
  discountAmount: number;
  reason: string | null;
};

type CheckoutFeeResponse = {
  reservationFeePerTicket: number;
  deliveryFee: number;
};

type BookingDeliveryMethod = 'PICKUP' | 'DELIVERY';
type BookingPaymentMethod = 'BANK_TRANSFER' | 'CREDIT_CARD';

// common.service.ticket.payment.enums.BankCompany와 동일한 코드/표시명.
const BANK_COMPANIES = [
  { code: 'KB', name: 'KB국민은행' },
  { code: 'SHINHAN', name: '신한은행' },
  { code: 'WOORI', name: '우리은행' },
  { code: 'HANA', name: '하나은행' },
  { code: 'NH', name: 'NH농협은행' },
  { code: 'IBK', name: 'IBK기업은행' },
  { code: 'KAKAO', name: '카카오뱅크' },
  { code: 'TOSS', name: '토스뱅크' },
  { code: 'BUSAN', name: '부산은행' },
] as const;
type BankCompany = typeof BANK_COMPANIES[number]['code'];
type BookingPaymentResponse = {
  pgPaymentId?: string | null;
  cardCompany?: CardCompany;
  maskedCardNumber?: string;
  selectedSeats?: SeatResponse[];
  reservationId: number;
  orderId: string;
  paymentNo: string;
  method: BookingPaymentMethod;
  status: string;
  amount: number;
  bankName: string | null;
  accountNumber: string | null;
  expiresAt: string | null;
};

function savedCardCheckout(activeToken: string): BookingPaymentResponse | null {
  try {
    const value = JSON.parse(sessionStorage.getItem(`ticksy.card-checkout:${activeToken}`) || 'null');
    return value?.method === 'CREDIT_CARD' && typeof value.paymentNo === 'string' && typeof value.amount === 'number'
      && ['READY', 'PAID'].includes(value.status)
      ? { ...value, selectedSeats: Array.isArray(value.selectedSeats) ? value.selectedSeats : undefined }
      : null;
  } catch { return null; }
}

type BookingOrdererInfo = {
  name: string;
  phoneNumber: string;
  email: string;
};

type BookingDeliveryInfo = {
  recipientName: string;
  recipientPhone: string;
  zipCode: string;
  address: string;
  detailAddress: string;
  deliveryMessage: string;
};

type UserInfoResponse = {
  userId: string;
  name: string;
  phoneNumber: string;
  email: string;
  address: string | null;
};

type UserAddressResponse = {
  addressId: number;
  recipientName: string;
  recipientPhone: string;
  zipCode: string;
  address: string;
  detailAddress: string | null;
  defaultAddress: boolean;
};

type PageResponse<T> = {
  content: T[];
  totalPages: number;
  totalElements: number;
  number: number;
  size: number;
};

const initialLoginForm: LoginForm = {
  userId: '',
  password: '',
};

const initialSignupForm: SignupForm = {
  userId: '',
  password: '',
  passwordConfirm: '',
  name: '',
  phoneNumber: '',
  email: '',
  birthDate: '',
};

const initialFindIdForm = {
  name: '',
  phoneNumber: '',
  email: '',
};

const initialFindPasswordForm = {
  userId: '',
  name: '',
  phoneNumber: '',
  email: '',
  password: '',
  passwordConfirm: '',
};

const savedLoginIdCookieName = 'ticksy.savedLoginId';
const categories = [
  ['콘서트', '🎤'],
  ['뮤지컬/연극', '🎭'],
  ['팬클럽/팬미팅', '💝'],
  ['클래식', '🎻'],
  ['전시/행사', '🖼'],
] as const;
const calendarWeekdays = ['일', '월', '화', '수', '목', '금', '토'];
const categoryPageConfigs: Record<
  'concertList' | 'musicalPlayList' | 'fanclubFanmeetingList' | 'classicList' | 'exhibitionEventList',
  {
  label: string;
  genre: EventGenre;
  emptyMessage: string;
  }
> = {
  concertList: {
    label: '콘서트',
    genre: 'CONCERT',
    emptyMessage: '현재 예매 가능한 콘서트가 없습니다.',
  },
  musicalPlayList: {
    label: '뮤지컬/연극',
    genre: 'MUSICAL_PLAY',
    emptyMessage: '현재 예매 가능한 뮤지컬/연극 공연이 없습니다.',
  },
  fanclubFanmeetingList: {
    label: '팬클럽/팬미팅',
    genre: 'FANCLUB_FANMEETING',
    emptyMessage: '현재 예매 가능한 팬클럽/팬미팅 공연이 없습니다.',
  },
  classicList: {
    label: '클래식',
    genre: 'CLASSIC',
    emptyMessage: '현재 예매 가능한 클래식 공연이 없습니다.',
  },
  exhibitionEventList: {
    label: '전시/행사',
    genre: 'EXHIBITION_EVENT',
    emptyMessage: '현재 예매 가능한 전시/행사가 없습니다.',
  },
};
const homeEventTabs: Array<{ key: HomeEventTab; label: string; endpoint: string; emptyMessage: string }> = [
  {
    key: 'festival',
    label: '페스티벌',
    endpoint: '/ticket/api/v1/event/cards/festival',
    emptyMessage: '판매 중인 페스티벌 공연이 없습니다.',
  },
  {
    key: 'openSoon',
    label: '오픈 예정 공연',
    endpoint: '/ticket/api/v1/event/cards/open-soon',
    emptyMessage: '10일 안에 오픈 예정인 공연이 없습니다.',
  },
  {
    key: 'weekly',
    label: '이 주의 추천공연',
    endpoint: '/ticket/api/v1/event/cards/weekly',
    emptyMessage: '2주 안에 진행되는 추천 공연이 없습니다.',
  },
];

function getPageFromLocation(): Page {
  const page = new URLSearchParams(window.location.search).get('page');

  if (
    page === 'search' ||
    page === 'login' ||
    page === 'signup' ||
    page === 'findId' ||
    page === 'findPassword' ||
    page === 'eventDetail' ||
    page === 'concertList' ||
    page === 'musicalPlayList' ||
    page === 'fanclubFanmeetingList' ||
    page === 'classicList' ||
    page === 'exhibitionEventList' ||
    page === 'myTicket' ||
    page === 'customerService' ||
    page === 'bookingWindow'
  ) {
    return page;
  }

  return 'home';
}

function getUrlForPage(page: Page, href = window.location.href) {
  const url = new URL(href);

  if (page !== 'bookingWindow') {
    url.searchParams.delete('activeToken');
    url.searchParams.delete('activeTokenExpiresAt');
  }

  if (page !== 'search') {
    url.searchParams.delete('keyword');
    url.searchParams.delete('field');
    url.searchParams.delete('searchPage');
  }

  if (page !== 'customerService') {
    url.searchParams.delete('serviceTab');
    url.searchParams.delete('guideTab');
    url.searchParams.delete('noticeId');
  }

  if (page !== 'login' && page !== 'myTicket') url.searchParams.delete('explanationId');

  if (page === 'home') {
    url.searchParams.delete('page');
    url.searchParams.delete('eventGroupCode');
    url.searchParams.delete('eventId');
  } else if (page === 'bookingWindow') {
    url.searchParams.set('page', page);
  } else if (page !== 'eventDetail') {
    url.searchParams.set('page', page);
    url.searchParams.delete('eventGroupCode');
    url.searchParams.delete('eventId');
  } else {
    url.searchParams.set('page', page);
    url.searchParams.delete('eventId');
  }

  return `${url.pathname}${url.search}${url.hash}`;
}

function returnBookingOpenerToLogin() {
  const opener = authentication.bookingOpener();
  if (!opener) return false;

  try {
    clearAuthenticationStorage(opener.sessionStorage);
    opener.location.replace(getUrlForPage('login', opener.location.href));
    return true;
  } catch {
    return false;
  }
}

function formatDateInput(date: Date) {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');

  return `${year}-${month}-${day}`;
}

function getCalendarMonthFromValue(value: string) {
  const [year, month] = value.split('-').map(Number);
  const today = new Date();

  if (!year || !month) {
    return new Date(today.getFullYear(), today.getMonth(), 1);
  }

  return new Date(year, month - 1, 1);
}

function getCalendarDays(monthDate: Date) {
  const year = monthDate.getFullYear();
  const month = monthDate.getMonth();
  const firstDay = new Date(year, month, 1);
  const startDate = new Date(year, month, 1 - firstDay.getDay());

  return Array.from({ length: 42 }, (_, index) => {
    const date = new Date(startDate);
    date.setDate(startDate.getDate() + index);

    return {
      date,
      dateText: formatDateInput(date),
      isCurrentMonth: date.getMonth() === month,
    };
  });
}

function getScheduleDateLabel(eventDateTime: string) {
  const match = eventDateTime.match(/(\d{4})년\s*(\d{1,2})월\s*(\d{1,2})일/);

  if (!match) {
    return eventDateTime;
  }

  return `${match[1]}.${match[2].padStart(2, '0')}.${match[3].padStart(2, '0')}`;
}

function getScheduleTimeLabel(eventDateTime: string) {
  const match = eventDateTime.match(/(\d{1,2})시\s*(\d{1,2})분/);

  if (!match) {
    return eventDateTime;
  }

  return `${match[1].padStart(2, '0')}:${match[2].padStart(2, '0')}`;
}

function getScheduleDateTimeLabel(eventDateTime: string) {
  return `${getScheduleDateLabel(eventDateTime)} ${getScheduleTimeLabel(eventDateTime)}`;
}

function formatRemainingTime(totalSeconds: number | null) {
  if (totalSeconds === null) {
    return '--:--';
  }

  const minutes = Math.floor(totalSeconds / 60);
  const seconds = totalSeconds % 60;
  return `${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}`;
}

function getSeatGradeLabel(grade: EventSeatPrice['grade']) {
  return `${grade}석`;
}

function formatCouponBenefit(coupon: UserCouponResponse['coupon']) {
  const benefit = coupon.discountType === 'PERCENT'
    ? `${coupon.discountValue}% 할인`
    : `${coupon.discountValue.toLocaleString()}원 할인`;
  const conditions = [
    coupon.maxDiscountAmount ? `최대 ${coupon.maxDiscountAmount.toLocaleString()}원` : '',
    coupon.minOrderAmount ? `${coupon.minOrderAmount.toLocaleString()}원 이상` : '',
  ].filter(Boolean);

  return conditions.length ? `${benefit} · ${conditions.join(' · ')}` : benefit;
}

function formatTicketingEventRange(event: TicketingEvent) {
  if (!event.eventStartDate) {
    return '';
  }

  if (!event.eventEndDate || event.eventStartDate === event.eventEndDate) {
    return event.eventStartDate;
  }

  return `${event.eventStartDate} ~ ${event.eventEndDate}`;
}

function getDistinctSeatPrices(seatPrices: EventSeatPrice[]) {
  const seatPriceMap = seatPrices.reduce<Map<EventSeatPrice['grade'], EventSeatPrice>>((priceMap, seatPrice) => {
    const currentSeatPrice = priceMap.get(seatPrice.grade);

    if (!currentSeatPrice || seatPrice.price < currentSeatPrice.price) {
      priceMap.set(seatPrice.grade, seatPrice);
    }

    return priceMap;
  }, new Map());

  return Array.from(seatPriceMap.values()).sort((firstPrice, secondPrice) =>
    secondPrice.price - firstPrice.price,
  );
}

function normalizeLayoutKey(value: string) {
  return String(value || '')
    .trim()
    .replace(/^area-2f-/, '')
    .replace(/^area-1f-/, '')
    .replace(/^area-vip-/, '')
    .replace(/^area-floor-/, '')
    .replace(/^area-/, '');
}

function getAreaKeyFromElement(element: Element) {
  return element.getAttribute('data-layout-key') || normalizeLayoutKey(element.id);
}

function getAreaDisplayName(area?: AreaResponse | null) {
  if (!area) {
    return '-';
  }

  return `${area.areaName || area.layoutKey || area.areaId} · ${getSeatGradeLabel(area.grade)}`;
}

function getDistinctAreaPrices(areas: AreaResponse[]) {
  const areaPriceMap = areas.reduce<Map<EventSeatPrice['grade'], AreaResponse>>((priceMap, area) => {
    const currentArea = priceMap.get(area.grade);

    if (!currentArea || area.price > currentArea.price) {
      priceMap.set(area.grade, area);
    }

    return priceMap;
  }, new Map());

  return Array.from(areaPriceMap.values()).sort((firstArea, secondArea) => secondArea.price - firstArea.price);
}

function getBookingEventIdFromLocation() {
  return Number(new URLSearchParams(window.location.search).get('eventId')) || 0;
}

function getBookingEventGroupCodeFromLocation() {
  return new URLSearchParams(window.location.search).get('eventGroupCode') || '';
}

function getBookingActiveTokenFromLocation() {
  return new URLSearchParams(window.location.search).get('activeToken') || '';
}

function getBookingActiveTokenExpiresAtFromLocation() {
  return new URLSearchParams(window.location.search).get('activeTokenExpiresAt') || '';
}

function getWaitingTokenStorageKey(eventId: number) {
  return `ticksy.waitingToken.${eventId}`;
}

function getActiveTokenStorageKey(eventId: number) {
  return `ticksy.activeToken.${eventId}`;
}

function getActiveTokenExpiresAtStorageKey(eventId: number) {
  return `ticksy.activeTokenExpiresAt.${eventId}`;
}

function saveWaitingToken(eventId: number, token: string) {
  if (token) {
    sessionStorage.setItem(getWaitingTokenStorageKey(eventId), token);
  }
}

function getSavedWaitingToken(eventId: number) {
  return sessionStorage.getItem(getWaitingTokenStorageKey(eventId)) || '';
}

function removeSavedWaitingToken(eventId: number) {
  sessionStorage.removeItem(getWaitingTokenStorageKey(eventId));
}

function saveActiveToken(eventId: number, token: string, expiresAt?: string | null) {
  if (token) {
    sessionStorage.setItem(getActiveTokenStorageKey(eventId), token);
  }

  if (expiresAt) {
    sessionStorage.setItem(getActiveTokenExpiresAtStorageKey(eventId), expiresAt);
  }
}

function removeSavedActiveToken(eventId: number) {
  sessionStorage.removeItem(getActiveTokenStorageKey(eventId));
  sessionStorage.removeItem(getActiveTokenExpiresAtStorageKey(eventId));
}

function wait(milliseconds: number) {
  return new Promise((resolve) => {
    window.setTimeout(resolve, milliseconds);
  });
}

function releaseWaitingToken(eventId: number, token: string) {
  releaseQueueToken(eventId, token, 'waiting');
}

function releaseActiveToken(eventId: number, token: string) {
  removeSavedActiveToken(eventId);
  releaseQueueToken(eventId, token, 'active');
}

function releaseActiveTokenWhenWindowCloses(
  bookingWindow: Window,
  eventId: number,
  activeToken: string,
) {
  const timer = window.setInterval(() => {
    if (!bookingWindow.closed) return;
    window.clearInterval(timer);
    releaseActiveToken(eventId, activeToken);
  }, 500);
}

function releaseQueueToken(eventId: number, token: string, tokenType: 'waiting' | 'active') {
  const accessToken = authentication.storage.getItem('ticksy.accessToken');

  if (!eventId || !token || !accessToken) {
    return;
  }

  fetch(`/queue/api/v1/queue/events/${eventId}/leave`, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      [tokenType === 'waiting' ? 'X-Waiting-Token' : 'X-Active-Token']: token,
    },
    keepalive: true,
  }).catch(() => undefined);

  if (tokenType === 'active') {
    fetch(`/ticket/api/v1/captcha/events/${eventId}/session/close`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${accessToken}`, 'X-Active-Token': token },
      keepalive: true,
    }).catch(() => undefined);
  }
}

function buildBookingWindowUrl(eventId: number, eventGroupCode: string, activeToken: string, activeTokenExpiresAt?: string | null) {
  const bookingUrl = new URL(window.location.href);
  bookingUrl.searchParams.set('page', 'bookingWindow');
  bookingUrl.searchParams.set('eventId', String(eventId));
  bookingUrl.searchParams.set('eventGroupCode', eventGroupCode);
  bookingUrl.searchParams.set('activeToken', activeToken);
  if (activeTokenExpiresAt) {
    bookingUrl.searchParams.set('activeTokenExpiresAt', activeTokenExpiresAt);
  }

  return `${bookingUrl.pathname}${bookingUrl.search}${bookingUrl.hash}`;
}

function escapeHtml(value: string) {
  return value
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

function writeQueueWindowMessage(
  bookingWindow: Window,
  title: string,
  message: string,
  detail = '',
  animatedTitle = false,
) {
  const safeTitle = escapeHtml(title);
  const safeMessage = escapeHtml(message);
  const safeDetail = escapeHtml(detail);
  const titleDots = animatedTitle
    ? '<span class="waiting-dots" aria-hidden="true"><i>.</i><i>.</i><i>.</i></span>'
    : '';

  bookingWindow.document.open();
  bookingWindow.document.write(`
    <!doctype html>
    <html lang="ko">
      <head>
        <meta charset="UTF-8" />
        <title>Tickey 예매 대기</title>
        <link rel="stylesheet" href="/fonts.css" />
        <style>
          body {
            align-items: center;
            background: #f5f6f8;
            color: #1f2937;
            display: flex;
            font-family: var(--app-font);
            height: 100vh;
            justify-content: center;
            margin: 0;
          }
          main {
            background: #fff;
            border: 1px solid #e5e7eb;
            border-radius: 18px;
            box-shadow: 0 18px 45px rgba(15, 23, 42, 0.12);
            max-width: 420px;
            padding: 32px;
            text-align: center;
            width: calc(100% - 48px);
          }
          h1 { font-size: 22px; margin: 0 0 12px; }
          p { line-height: 1.6; margin: 0; }
          small { color: #6b7280; display: block; margin-top: 12px; }
          .waiting-dots {
            display: inline-flex;
            gap: 1px;
            margin-left: 2px;
            width: 24px;
          }
          .waiting-dots i {
            animation: waveDot 1.8s ease-in-out infinite;
            display: inline-block;
            font-style: normal;
          }
          .waiting-dots i:nth-child(2) {
            animation-delay: 0.18s;
          }
          .waiting-dots i:nth-child(3) {
            animation-delay: 0.36s;
          }
          @keyframes waveDot {
            0%, 70%, 100% {
              opacity: 0.35;
              transform: translateY(0);
            }
            35% {
              opacity: 1;
              transform: translateY(-5px);
            }
          }
        </style>
      </head>
      <body>
        <main>
          <h1>${safeTitle}${titleDots}</h1>
          <p>${safeMessage}</p>
          ${safeDetail ? `<small>${safeDetail}</small>` : ''}
        </main>
      </body>
    </html>
  `);
  bookingWindow.document.close();
}

function isSeatAvailable(seat: SeatResponse) {
  return String(seat.status).toUpperCase() === 'AVAILABLE';
}

function getSeatKey(seat: SeatResponse) {
  return `${seat.zone}-${seat.seatRow}-${seat.seatCol}`;
}

function getCookie(name: string) {
  const cookieValue = document.cookie
    .split('; ')
    .find((cookie) => cookie.startsWith(`${name}=`))
    ?.split('=')
    .slice(1)
    .join('=') || '';

  try {
    return decodeURIComponent(cookieValue);
  } catch {
    return '';
  }
}

function setCookie(name: string, value: string, maxAgeSeconds: number) {
  document.cookie = `${name}=${encodeURIComponent(value)}; path=/; max-age=${maxAgeSeconds}; SameSite=Lax`;
}

function deleteCookie(name: string) {
  document.cookie = `${name}=; path=/; max-age=0; SameSite=Lax`;
}

function App() {
  const [searchQuery, setSearchQuery] = useState(readSearch);
  const [page, setPage] = useState<Page>(() => getPageFromLocation());
  const [myTicketViewKey, setMyTicketViewKey] = useState<number>(0);
  const [customerServiceTab, setCustomerServiceTab] = useState<CustomerServiceTab>(() => {
    const tab = new URLSearchParams(window.location.search).get('serviceTab');
    return tab === 'guide' || tab === 'faq' || tab === 'inquiry' ? tab : 'notice';
  });
  const [guideTab, setGuideTab] = useState<GuideTab>(() => {
    const tab = new URLSearchParams(window.location.search).get('guideTab');
    return tab === 'cancel' || tab === 'delivery' ? tab : 'booking';
  });
  const [selectedEventGroupCode, setSelectedEventGroupCode] = useState(
    () => new URLSearchParams(window.location.search).get('eventGroupCode') || '',
  );
  const [loginUserName, setLoginUserName] = useState(
    () => sessionStorage.getItem('ticksy.userName') || '',
  );
  const [customAlert, setCustomAlert] = useState<CustomAlertState | null>(null);
  const returnToLogin = useCallback(() => {
    setLoginUserName('');
    setPage('login');
    window.history.replaceState({ page: 'login' }, '', getUrlForPage('login'));
  }, []);
  const handleSessionExpired = useCallback((message: string) => {
    if (getPageFromLocation() === 'bookingWindow') {
      setCustomAlert({ message, returnToLoginOnDismiss: true });
      return;
    }

    returnToLogin();
    setCustomAlert({ message });
  }, [returnToLogin]);
  useSessionExpiration(handleSessionExpired);

  const dismissCustomAlert = useCallback((confirmCloseWindow: boolean) => {
    if (customAlert?.returnToLoginOnDismiss) {
      if (returnBookingOpenerToLogin()) {
        window.close();
        return;
      }
      returnToLogin();
    } else if (confirmCloseWindow && customAlert?.closeWindowOnConfirm) {
      releaseActiveToken(getBookingEventIdFromLocation(), getBookingActiveTokenFromLocation());
      window.close();
    }

    setCustomAlert(null);
  }, [customAlert, returnToLogin]);

  const isFullAuthPage =
    page === 'login' ||
    page === 'signup' ||
    page === 'findId' ||
    page === 'findPassword' ||
    page === 'bookingWindow';

  useEffect(() => {
    window.history.replaceState({ page: getPageFromLocation() }, '', window.location.href);

    function handlePopState() {
      const searchParams = new URLSearchParams(window.location.search);
      const nextServiceTab = searchParams.get('serviceTab');
      const nextGuideTab = searchParams.get('guideTab');
      setSearchQuery(readSearch());
      const nextPage: Page = getPageFromLocation();
      setPage(nextPage);
      if (nextPage === 'myTicket') setMyTicketViewKey((current) => current + 1);
      setSelectedEventGroupCode(searchParams.get('eventGroupCode') || '');
      setCustomerServiceTab(
        nextServiceTab === 'guide' || nextServiceTab === 'faq' || nextServiceTab === 'inquiry'
          ? nextServiceTab
          : 'notice',
      );
      setGuideTab(nextGuideTab === 'cancel' || nextGuideTab === 'delivery' ? nextGuideTab : 'booking');
    }

    window.addEventListener('popstate', handlePopState);

    return () => window.removeEventListener('popstate', handlePopState);
  }, []);

  useEffect(() => {
    const nativeAlert = window.alert;
    window.alert = (message?: unknown) => {
      const nextAlert = message && typeof message === 'object' && 'message' in message
        ? {
            message: String(message.message ?? ''),
            closeWindowOnConfirm: Boolean((message as CustomAlertState).closeWindowOnConfirm),
          }
        : { message: String(message ?? '') };
      setCustomAlert((current) => current?.returnToLoginOnDismiss || current?.closeWindowOnConfirm ? current : nextAlert);
    };

    return () => {
      window.alert = nativeAlert;
    };
  }, []);

  useEffect(() => {
    if (!customAlert || customAlert.closeWindowOnConfirm) {
      return;
    }

    function closeOnEscape(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        dismissCustomAlert(false);
      }
    }

    document.addEventListener('keydown', closeOnEscape);
    return () => document.removeEventListener('keydown', closeOnEscape);
  }, [customAlert, dismissCustomAlert]);

  function navigateToPage(nextPage: Page, explanationId?: number): void {
    if (nextPage !== 'search') {
      setSearchQuery((current) => ({ ...current, keyword: '', page: 0 }));
    }
    setPage(nextPage);

    let nextUrl: string = getUrlForPage(nextPage);
    if (nextPage === 'myTicket' && explanationId !== undefined) {
      const url: URL = new URL(nextUrl, window.location.href);
      url.searchParams.set('explanationId', String(explanationId));
      nextUrl = `${url.pathname}${url.search}${url.hash}`;
      // 현재 URL과 같더라도 닫힌 소명 상세를 다시 연다.
      setMyTicketViewKey((current) => current + 1);
    }
    const currentUrl = `${window.location.pathname}${window.location.search}${window.location.hash}`;

    if (nextUrl === currentUrl) {
      return;
    }

    if (page === 'login' && nextPage === 'home') {
      window.history.replaceState({ page: nextPage }, '', nextUrl);
      return;
    }

    window.history.pushState({ page: nextPage }, '', nextUrl);
  }

  function navigateToEventDetail(eventGroupCode: string) {
    const url = new URL(window.location.href);
    url.searchParams.set('page', 'eventDetail');
    url.searchParams.set('eventGroupCode', eventGroupCode);
    url.searchParams.delete('keyword');
    url.searchParams.delete('field');
    url.searchParams.delete('searchPage');

    setSearchQuery((current) => ({ ...current, keyword: '', page: 0 }));
    setPage('eventDetail');
    setSelectedEventGroupCode(eventGroupCode);
    window.history.pushState(
      { page: 'eventDetail', eventGroupCode },
      '',
      `${url.pathname}${url.search}${url.hash}`,
    );
  }

  function navigateToCustomerService(tab: CustomerServiceTab, nextGuideTab: GuideTab = 'booking') {
    const url = new URL(window.location.href);
    url.searchParams.set('page', 'customerService');
    url.searchParams.set('serviceTab', tab);
    if (tab === 'guide') {
      url.searchParams.set('guideTab', nextGuideTab);
    } else {
      url.searchParams.delete('guideTab');
    }
    url.searchParams.delete('noticeId');
    url.searchParams.delete('keyword');
    url.searchParams.delete('field');
    url.searchParams.delete('searchPage');
    url.searchParams.delete('eventGroupCode');
    url.searchParams.delete('eventId');

    setSearchQuery((current) => ({ ...current, keyword: '', page: 0 }));
    setPage('customerService');
    setCustomerServiceTab(tab);
    setGuideTab(nextGuideTab);
    window.history.pushState(
      { page: 'customerService', serviceTab: tab, guideTab: nextGuideTab },
      '',
      `${url.pathname}${url.search}${url.hash}`,
    );
    window.scrollTo(0, 0);
  }

  function navigateToSearch(query: SearchQuery) {
    const url = new URL(window.location.href);
    url.searchParams.set('page', 'search');
    url.searchParams.set('keyword', query.keyword);
    url.searchParams.set('field', query.field);
    url.searchParams.set('searchPage', String(query.page));
    url.searchParams.delete('eventGroupCode');
    url.searchParams.delete('eventId');
    window.history.pushState({}, '', url);
    setSearchQuery(query);
    setPage('search');
    window.scrollTo(0, 0);
  }

  async function logout() {
    const refreshToken = sessionStorage.getItem('ticksy.refreshToken');

    try {
      if (refreshToken) {
        await request<void>('/auth/api/v1/logout', {
          method: 'POST',
          headers: {
            'Authorization-Refresh': `Bearer ${refreshToken}`,
          },
        });
      }
    } finally {
      clearLoginStorage();
      setLoginUserName('');
      navigateToPage('home');
    }
  }

  return (
    <main className="app-shell">
      {!isFullAuthPage && (
        <Header
          key={searchQuery.keyword + searchQuery.field}
          searchQuery={searchQuery}
          onSearch={navigateToSearch}
          currentPage={page}
          customerServiceTab={customerServiceTab}
          loginUserName={loginUserName}
          onLogout={logout}
          onNavigate={navigateToPage}
          onOpenExplanation={(id) => navigateToPage('myTicket', id)}
          onNavigateToCustomerService={navigateToCustomerService}
        />
      )}
      {page === 'home' && <HomePage onSelectEvent={navigateToEventDetail} />}
      {page === 'search' && <SearchResultsPage query={searchQuery} onSearch={navigateToSearch} onSelectEvent={navigateToEventDetail} />}
      {(page === 'concertList' ||
        page === 'musicalPlayList' ||
        page === 'fanclubFanmeetingList' ||
        page === 'classicList' ||
        page === 'exhibitionEventList') && (
        <CategoryEventListPage
          key={page}
          config={categoryPageConfigs[page]}
          onSelectEvent={navigateToEventDetail}
        />
      )}
      {page === 'eventDetail' && (
        <EventDetailPage
          eventGroupCode={selectedEventGroupCode}
          isLoggedIn={Boolean(loginUserName)}
          onNavigate={navigateToPage}
        />
      )}
      {page === 'myTicket' && <MyTicketPage key={myTicketViewKey} request={request} onWithdrawn={() => {
        clearLoginStorage();
        setLoginUserName('');
        navigateToPage('home');
      }} onPasswordChanged={() => { void logout().catch(() => {}); }} />}
      {page === 'customerService' && (
        <CustomerServicePage
          activeTab={customerServiceTab}
          activeGuideTab={guideTab}
          isLoggedIn={Boolean(loginUserName)}
          request={request}
          onTabChange={(tab) => navigateToCustomerService(tab, guideTab)}
          onGuideTabChange={(tab) => navigateToCustomerService('guide', tab)}
          onLogin={() => navigateToPage('login')}
        />
      )}
      {page === 'bookingWindow' && !customAlert?.returnToLoginOnDismiss && <BookingWindowPage />}
      {page === 'login' && <LoginPage onLoginSuccess={setLoginUserName} onNavigate={navigateToPage}
        afterLogin={new URLSearchParams(window.location.search).has('explanationId') ? 'myTicket' : 'home'} />}
      {page === 'signup' && <SignupPage onNavigate={navigateToPage} />}
      {page === 'findId' && <FindIdPage onNavigate={navigateToPage} />}
      {page === 'findPassword' && <FindPasswordPage onNavigate={navigateToPage} />}
      {!isFullAuthPage && <SiteFooter onNavigateToCustomerService={navigateToCustomerService} />}
      {!isFullAuthPage && <TopButton />}
      <CustomAlertModal
        alert={customAlert}
        onClose={() => dismissCustomAlert(true)}
      />
    </main>
  );
}

function CustomAlertModal({
  alert,
  onClose,
}: {
  alert: CustomAlertState | null;
  onClose: () => void;
}) {
  if (!alert) {
    return null;
  }

  return (
    <div className="custom-alert-backdrop" role="presentation" onMouseDown={alert.closeWindowOnConfirm ? undefined : onClose}>
      <section
        className="custom-alert-modal"
        role="alertdialog"
        aria-modal="true"
        aria-labelledby="custom-alert-title"
        aria-describedby="custom-alert-message"
        onMouseDown={(event) => event.stopPropagation()}
      >
        <div className="custom-alert-icon"><span className="tossface-icon" aria-hidden="true">⚠</span></div>
        <h2 id="custom-alert-title">안내</h2>
        <p id="custom-alert-message">{alert.message}</p>
        <button className="custom-alert-button" type="button" autoFocus onClick={onClose}>
          확인
        </button>
      </section>
    </div>
  );
}

function Header({
  searchQuery,
  onSearch,
  currentPage,
  customerServiceTab,
  loginUserName,
  onLogout,
  onNavigate,
  onOpenExplanation,
  onNavigateToCustomerService,
}: {
  searchQuery: SearchQuery;
  onSearch: (query: SearchQuery) => void;
  currentPage: Page;
  customerServiceTab: CustomerServiceTab;
  loginUserName: string;
  onLogout: () => void;
  onNavigate: (page: Page) => void;
  onOpenExplanation: (explanationId: number) => void;
  onNavigateToCustomerService: (tab: CustomerServiceTab, guideTab?: GuideTab) => void;
}) {
  const [keyword, setKeyword] = useState(searchQuery.keyword);
  const [field, setField] = useState(searchQuery.field);
  const [isSearchFieldOpen, setIsSearchFieldOpen] = useState(false);
  const searchFieldRef = useRef<HTMLDivElement>(null);

  const searchFields: Array<{ value: SearchQuery['field']; label: string }> = [
    { value: 'ALL', label: '전체' },
    { value: 'TITLE', label: '공연' },
    { value: 'ARTIST', label: '아티스트' },
    { value: 'VENUE', label: '장소' },
  ];
  const selectedSearchFieldLabel = searchFields.find((item) => item.value === field)?.label ?? '전체';

  useEffect(() => {
    function closeSearchField(event: MouseEvent) {
      if (!searchFieldRef.current?.contains(event.target as Node)) {
        setIsSearchFieldOpen(false);
      }
    }

    document.addEventListener('mousedown', closeSearchField);
    return () => document.removeEventListener('mousedown', closeSearchField);
  }, []);

  function submitSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (keyword.trim()) onSearch({ keyword: keyword.trim(), field, page: 0 });
  }

  function navigateFromHeader(nextPage: Page) {
    setKeyword('');
    setIsSearchFieldOpen(false);
    onNavigate(nextPage);
  }

  return (
    <header className="site-header">
      <div className="top-menu">
        {loginUserName ? (
          <span className="welcome-message">
            <em>{loginUserName}</em>님 환영합니다
          </span>
        ) : (
          <button
            className={currentPage === 'login' ? 'active-link' : ''}
            type="button"
            onClick={() => navigateFromHeader('login')}
          >
            로그인
          </button>
        )}
        <span aria-hidden="true">|</span>
        {loginUserName ? (
          <button type="button" onClick={() => { setKeyword(''); onLogout(); }}>
            로그아웃
          </button>
        ) : (
          <button
            className={currentPage === 'signup' ? 'active-link' : ''}
            type="button"
            onClick={() => navigateFromHeader('signup')}
          >
            회원가입
          </button>
        )}
        <span aria-hidden="true">|</span>
        <button
          className={currentPage === 'customerService' && customerServiceTab !== 'guide' ? 'active-link' : ''}
          type="button"
          onClick={() => onNavigateToCustomerService('notice')}
        >
          고객센터
        </button>
        <span aria-hidden="true">|</span>
        <button
          className={currentPage === 'customerService' && customerServiceTab === 'guide' ? 'active-link' : ''}
          type="button"
          onClick={() => onNavigateToCustomerService('guide')}
        >
          이용안내
        </button>
        {loginUserName && <HeaderNotifications key={loginUserName} request={request} onOpenExplanation={onOpenExplanation} />}
      </div>

      <div className="brand-row">
        <button className="brand" type="button" onClick={() => navigateFromHeader('home')}>
          <span className="brand-dot" aria-hidden="true" />
          <span>Ticksy</span>
        </button>
        <form className="search-bar" role="search" onSubmit={submitSearch}>
          <div className="search-field-select" ref={searchFieldRef}>
            <button
              className="search-field-trigger"
              type="button"
              aria-label="검색 조건"
              aria-haspopup="listbox"
              aria-expanded={isSearchFieldOpen}
              onClick={() => setIsSearchFieldOpen((current) => !current)}
              onKeyDown={(event) => {
                if (event.key === 'Escape') setIsSearchFieldOpen(false);
                if (event.key === 'ArrowDown') {
                  event.preventDefault();
                  setIsSearchFieldOpen(true);
                }
              }}
            >
              <span>{selectedSearchFieldLabel}</span>
              <span className="search-field-chevron" aria-hidden="true" />
            </button>
            {isSearchFieldOpen && (
              <div className="search-field-menu" role="listbox" aria-label="검색 조건 목록">
                {searchFields.map((item) => (
                  <button
                    className={item.value === field ? 'selected' : ''}
                    type="button"
                    role="option"
                    aria-selected={item.value === field}
                    key={item.value}
                    onClick={() => {
                      setField(item.value);
                      setIsSearchFieldOpen(false);
                    }}
                  >
                    <span>{item.label}</span>
                    {item.value === field && <span aria-hidden="true">✓</span>}
                  </button>
                ))}
              </div>
            )}
          </div>
          <input aria-label="공연 검색" placeholder="공연·아티스트·장소 검색" value={keyword} maxLength={100} onChange={(event) => setKeyword(event.target.value)} />
          <button className="search-submit" type="submit" aria-label="검색"><span className="tossface-icon" aria-hidden="true">🔍</span></button>
        </form>
      </div>

      <nav className="category-nav" aria-label="공연 카테고리">
        <div className="category-links">
          {categories.map(([category, icon]) => (
            <button
              className={
                (currentPage === 'concertList' && category === '콘서트') ||
                (currentPage === 'musicalPlayList' && category === '뮤지컬/연극') ||
                (currentPage === 'fanclubFanmeetingList' && category === '팬클럽/팬미팅') ||
                (currentPage === 'classicList' && category === '클래식') ||
                (currentPage === 'exhibitionEventList' && category === '전시/행사')
                  ? 'active-category'
                  : ''
              }
              type="button"
              key={category}
              onClick={() => {
                if (category === '콘서트') {
                  navigateFromHeader('concertList');
                } else if (category === '뮤지컬/연극') {
                  navigateFromHeader('musicalPlayList');
                } else if (category === '팬클럽/팬미팅') {
                  navigateFromHeader('fanclubFanmeetingList');
                } else if (category === '클래식') {
                  navigateFromHeader('classicList');
                } else if (category === '전시/행사') {
                  navigateFromHeader('exhibitionEventList');
                }
              }}
            >
              <span className="tossface-icon" aria-hidden="true">{icon}</span> {category}
            </button>
          ))}
        </div>
        <button
          className={currentPage === 'myTicket' ? 'my-ticket active-category' : 'my-ticket'}
          type="button"
          onClick={() => navigateFromHeader(loginUserName ? 'myTicket' : 'login')}
        >
          <span className="tossface-icon" aria-hidden="true">🎟</span> 마이티켓
        </button>
      </nav>
    </header>
  );
}

function HomePage({ onSelectEvent }: { onSelectEvent: (eventGroupCode: string) => void }) {
  const [soonestOnSaleEvents, setSoonestOnSaleEvents] = useState<TicketingEvent[]>([]);
  const [homeEventTab, setHomeEventTab] = useState<HomeEventTab>('festival');
  const [homeTabEvents, setHomeTabEvents] = useState<TicketingEvent[]>([]);
  const [posterStartIndex, setPosterStartIndex] = useState(0);
  const [visiblePosterCount, setVisiblePosterCount] = useState(5);
  const [isPosterSliding, setIsPosterSliding] = useState(false);
  const activePosterCount = Math.min(visiblePosterCount, soonestOnSaleEvents.length);
  const displayPosterCount =
    soonestOnSaleEvents.length > activePosterCount ? activePosterCount + 1 : activePosterCount;
  const visiblePosters =
    soonestOnSaleEvents.length > 0
      ? Array.from({ length: displayPosterCount }, (_, index) => {
          return soonestOnSaleEvents[(posterStartIndex + index) % soonestOnSaleEvents.length];
        })
      : [];
  const posterGapCount = Math.max(activePosterCount - 1, 0);
  const posterRailStyle = {
    '--poster-card-width': `calc((100% - ${posterGapCount * 22}px) / ${activePosterCount || 1})`,
  } as CSSProperties;

  useEffect(() => {
    async function loadSoonestOnSaleEvents() {
      try {
        const events = await request<TicketingEvent[]>('/ticket/api/v1/event/on-sale/soonest', {
          method: 'GET',
        });
        setSoonestOnSaleEvents(events);
        setPosterStartIndex(0);
      } catch {
        setSoonestOnSaleEvents([]);
      }
    }

    loadSoonestOnSaleEvents();
  }, []);

  useEffect(() => {
    async function loadHomeTabEvents() {
      const selectedTab = homeEventTabs.find((tab) => tab.key === homeEventTab);

      if (!selectedTab) {
        setHomeTabEvents([]);
        return;
      }

      try {
        const events = await request<TicketingEvent[]>(selectedTab.endpoint, {
          method: 'GET',
        });
        setHomeTabEvents(events);
      } catch {
        setHomeTabEvents([]);
      }
    }

    loadHomeTabEvents();
  }, [homeEventTab]);

  useEffect(() => {
    function syncVisiblePosterCount() {
      if (window.innerWidth <= 640) {
        setVisiblePosterCount(2);
        return;
      }

      if (window.innerWidth <= 1020) {
        setVisiblePosterCount(3);
        return;
      }

      setVisiblePosterCount(5);
    }

    syncVisiblePosterCount();
    window.addEventListener('resize', syncVisiblePosterCount);

    return () => window.removeEventListener('resize', syncVisiblePosterCount);
  }, []);

  const movePosters = useCallback((direction: 'prev' | 'next') => {
    if (soonestOnSaleEvents.length <= 1 || isPosterSliding) {
      return;
    }

    if (soonestOnSaleEvents.length <= activePosterCount) {
      setPosterStartIndex((currentIndex) => {
        if (direction === 'next') {
          return (currentIndex + 1) % soonestOnSaleEvents.length;
        }

        return (currentIndex - 1 + soonestOnSaleEvents.length) % soonestOnSaleEvents.length;
      });
      return;
    }

    if (direction === 'prev') {
      setPosterStartIndex((currentIndex) => (currentIndex - 1 + soonestOnSaleEvents.length) % soonestOnSaleEvents.length);
      return;
    }

    setIsPosterSliding(true);
    window.setTimeout(() => {
      setPosterStartIndex((currentIndex) => {
      if (direction === 'next') {
        return (currentIndex + 1) % soonestOnSaleEvents.length;
      }

      return (currentIndex - 1 + soonestOnSaleEvents.length) % soonestOnSaleEvents.length;
      });
      setIsPosterSliding(false);
    }, 420);
  }, [activePosterCount, isPosterSliding, soonestOnSaleEvents.length]);

  useEffect(() => {
    if (soonestOnSaleEvents.length <= activePosterCount || isPosterSliding) {
      return;
    }

    const rotationTimer = window.setInterval(() => {
      movePosters('next');
    }, 5000);

    return () => window.clearInterval(rotationTimer);
  }, [activePosterCount, isPosterSliding, movePosters, soonestOnSaleEvents.length]);

  function formatEventDateRange(event: TicketingEvent) {
    if (!event.eventStartDate) {
      return '';
    }

    if (!event.eventEndDate || event.eventStartDate === event.eventEndDate) {
      return event.eventStartDate;
    }

    return `${event.eventStartDate} ~ ${event.eventEndDate}`;
  }

  function handlePosterClick(event: TicketingEvent) {
    onSelectEvent(event.eventGroupCode);
  }

  const selectedHomeEventTab = homeEventTabs.find((tab) => tab.key === homeEventTab);
  const featuredEvent = soonestOnSaleEvents.find((event) => event.posterUrl) ?? soonestOnSaleEvents[0];
  const [featuredTitle, ...featuredSubtitle] = featuredEvent?.title.split(' - ') ?? [];
  const featuredDetails = featuredEvent
    ? [formatEventDateRange(featuredEvent), featuredEvent.venue].filter(Boolean)
    : [];

  return (
    <>
      <section className={`live-hero${featuredEvent?.posterUrl ? '' : ' live-hero-without-poster'}`} aria-labelledby="live-hero-title">
        <div className="live-hero-copy">
          {featuredEvent && <span className="live-eyebrow">예매 중</span>}
          <h1 id="live-hero-title">
            {featuredTitle || '공연 예매'}
            {featuredSubtitle.length > 0 && <span>{featuredSubtitle.join(' - ')}</span>}
          </h1>
          {featuredDetails.length > 0 && (
            <p className="live-hero-details">
              {featuredDetails.map((detail) => <span key={detail}>{detail}</span>)}
            </p>
          )}
          {featuredEvent ? (
            <button className="live-hero-link" type="button" onClick={() => handlePosterClick(featuredEvent)}>
              공연 상세 보기 <span aria-hidden="true">↗</span>
            </button>
          ) : (
            <a className="live-hero-link" href="#live-events">공연 둘러보기 <span aria-hidden="true">↓</span></a>
          )}
        </div>
        {featuredEvent?.posterUrl && (
          <div className="live-hero-poster">
            <img src={ticketAssetUrl(featuredEvent.posterUrl)} alt={`${featuredEvent.title} 포스터`} fetchPriority="high" />
          </div>
        )}
      </section>
      <section className="poster-carousel" id="live-events" aria-labelledby="live-events-title">
        <div className="live-section-heading">
          <h2 id="live-events-title">지금 예매할 수 있는 공연</h2>
          {soonestOnSaleEvents.length > activePosterCount && (
            <div className="carousel-controls">
              <button className="carousel-arrow" type="button" aria-label="이전 공연 보기" onClick={() => movePosters('prev')}>
                <ArrowIcon direction="left" />
              </button>
              <button className="carousel-arrow" type="button" aria-label="다음 공연 보기" onClick={() => movePosters('next')}>
                <ArrowIcon direction="right" />
              </button>
            </div>
          )}
        </div>
        <div className="poster-viewport">
          <div
            className={`poster-rail${isPosterSliding ? ' poster-rail-sliding' : ''}`}
            style={posterRailStyle}
          >
            {visiblePosters.map((event, index) => (
              <button
                className="poster-card"
                type="button"
                key={event.eventGroupCode}
                onClick={() => handlePosterClick(event)}
                aria-label={`${event.title} 공연 상세 보기`}
                aria-hidden={index >= activePosterCount || undefined}
                tabIndex={index >= activePosterCount ? -1 : undefined}
              >
                <div className="poster-art">
                  <img src={ticketAssetUrl(event.posterUrl)} alt="" decoding="async" loading="lazy" />
                </div>
                <strong>{event.title}</strong>
                <p>{event.artistName}</p>
                <small>{formatEventDateRange(event)}</small>
              </button>
            ))}
            {visiblePosters.length === 0 && (
              <div className="poster-empty">판매 중인 예정 공연이 없습니다.</div>
            )}
          </div>
        </div>
      </section>

      <section className="content-grid">
        <article className="wide-panel">
          <div className="section-tabs">
            {homeEventTabs.map((tab) => (
              <button
                className={homeEventTab === tab.key ? 'active-tab' : ''}
                type="button"
                key={tab.key}
                onClick={() => setHomeEventTab(tab.key)}
              >
                {tab.label}
              </button>
            ))}
          </div>
          <div className="mini-poster-grid">
            {homeTabEvents.map((event) => (
              <div className="mini-poster" key={event.eventGroupCode}>
                <button
                  className="mini-poster-image"
                  type="button"
                  onClick={() => handlePosterClick(event)}
                  aria-label={`${event.title} 공연 상세 보기`}
                >
                  <img src={ticketAssetUrl(event.posterUrl)} alt="" decoding="async" loading="lazy" />
                </button>
                <strong>{event.title}</strong>
                <span className="mini-poster-description">{event.artistName}</span>
              </div>
            ))}
            {homeTabEvents.length === 0 && (
              <p className="mini-poster-empty">
                {selectedHomeEventTab?.emptyMessage || '표시할 공연이 없습니다.'}
              </p>
            )}
          </div>
        </article>

      </section>
    </>
  );
}

function CategoryEventListPage({
  config,
  onSelectEvent,
}: {
  config: {
    label: string;
    genre: EventGenre;
    emptyMessage: string;
  };
  onSelectEvent: (eventGroupCode: string) => void;
}) {
  const eventPageSize = 5;
  const [events, setEvents] = useState<TicketingEvent[]>([]);
  const [eventSort, setEventSort] = useState<ConcertSort>('soonest');
  const [eventPage, setEventPage] = useState(0);
  const [hasMoreEvents, setHasMoreEvents] = useState(true);
  const [isLoading, setIsLoading] = useState(true);
  const eventLoaderRef = useRef<HTMLDivElement | null>(null);

  function changeEventSort(nextSort: ConcertSort) {
    if (nextSort === eventSort) {
      return;
    }

    setEvents([]);
    setEventPage(0);
    setHasMoreEvents(true);
    setEventSort(nextSort);
  }

  useEffect(() => {
    setEvents([]);
    setEventPage(0);
    setHasMoreEvents(true);
  }, [config.genre]);

  useEffect(() => {
    async function loadEvents() {
      setIsLoading(true);

      try {
        const nextEvents = await request<TicketingEvent[]>(
          `/ticket/api/v1/event/cards/genre/${config.genre}?sort=${eventSort}&page=${eventPage}&size=${eventPageSize}`,
          {
            method: 'GET',
          },
        );
        setEvents((currentEvents) => {
          if (eventPage === 0) {
            return nextEvents;
          }

          const eventMap = new Map(currentEvents.map((event) => [event.eventGroupCode, event]));
          nextEvents.forEach((event) => eventMap.set(event.eventGroupCode, event));

          return Array.from(eventMap.values());
        });
        setHasMoreEvents(nextEvents.length === eventPageSize);
      } catch {
        if (eventPage === 0) {
          setEvents([]);
        }
        setHasMoreEvents(false);
      } finally {
        setIsLoading(false);
      }
    }

    loadEvents();
  }, [config.genre, eventPage, eventSort]);

  useEffect(() => {
    const loaderElement = eventLoaderRef.current;

    if (!loaderElement || !hasMoreEvents) {
      return;
    }

    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting && !isLoading) {
          setEventPage((currentPage) => currentPage + 1);
        }
      },
      { rootMargin: '180px 0px' },
    );

    observer.observe(loaderElement);

    return () => observer.disconnect();
  }, [hasMoreEvents, isLoading]);

  return (
    <section className="category-list-page">
      <div className="category-list-header">
        <h1>{config.label}</h1>
        <div className="category-sort-tabs" role="group" aria-label={`${config.label} 정렬`}>
          <button
            className={eventSort === 'soonest' ? 'active-sort' : ''}
            type="button"
            aria-pressed={eventSort === 'soonest'}
            onClick={() => changeEventSort('soonest')}
          >
            공연 임박순
          </button>
          <button
            className={eventSort === 'latest' ? 'active-sort' : ''}
            type="button"
            aria-pressed={eventSort === 'latest'}
            onClick={() => changeEventSort('latest')}
          >
            최신순
          </button>
        </div>
      </div>

      <div className="concert-list">
        {isLoading && events.length === 0 && <p className="concert-list-empty" role="status">{config.label} 목록을 불러오는 중입니다.</p>}
        {!isLoading && events.length === 0 && (
          <p className="concert-list-empty">{config.emptyMessage}</p>
        )}
        {events.map((event) => (
          <button
            className="concert-list-card"
            type="button"
            key={event.eventGroupCode}
            onClick={() => onSelectEvent(event.eventGroupCode)}
          >
            <span className="concert-list-poster">
              {event.posterUrl && <img src={ticketAssetUrl(event.posterUrl)} alt="" loading="lazy" decoding="async" />}
            </span>
            <span className="concert-list-info">
              <strong>{event.title}</strong>
              <span className="concert-list-artist">{event.artistName}</span>
              <span className="concert-list-footer">
                <span className="concert-list-meta">
                  <small>{formatTicketingEventRange(event)}</small>
                  {event.venue && <small>{event.venue}</small>}
                </span>
                <span className="concert-list-arrow" aria-hidden="true">↗</span>
              </span>
            </span>
          </button>
        ))}
        <div className="concert-list-loader" ref={eventLoaderRef} role="status">
          {isLoading && events.length > 0 && `${config.label} 공연을 더 불러오는 중입니다.`}
        </div>
      </div>
    </section>
  );
}

function EventDetailPage({
  eventGroupCode,
  isLoggedIn,
  onNavigate,
}: {
  eventGroupCode: string;
  isLoggedIn: boolean;
  onNavigate: (page: Page) => void;
}) {
  const [eventDetail, setEventDetail] = useState<EventDetail | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [selectedScheduleDate, setSelectedScheduleDate] = useState('');
  const [selectedScheduleId, setSelectedScheduleId] = useState<number | null>(null);
  const [isScheduleAlertOpen, setIsScheduleAlertOpen] = useState(false);
  const [isLoginRequiredAlertOpen, setIsLoginRequiredAlertOpen] = useState(false);
  const [isQueueEntering, setIsQueueEntering] = useState(false);
  const [queueEntry, setQueueEntry] = useState<QueueEntryResponse | null>(null);

  useEffect(() => {
    async function loadEventDetail() {
      if (!eventGroupCode) {
        setEventDetail(null);
        setIsLoading(false);
        return;
      }

      setIsLoading(true);

      try {
        const detail = await request<EventDetail>(
          `/ticket/api/v1/event/select/group/${encodeURIComponent(eventGroupCode)}`,
          {
            method: 'GET',
          },
        );
        setEventDetail(detail);
        setSelectedScheduleDate('');
        setSelectedScheduleId(null);
      } catch {
        setEventDetail(null);
      } finally {
        setIsLoading(false);
      }
    }

    loadEventDetail();
  }, [eventGroupCode]);

  if (isLoading) {
    return <section className="event-detail-state">공연 정보를 불러오는 중입니다.</section>;
  }

  if (!eventDetail) {
    return (
      <section className="event-detail-state">
        <p>공연 정보를 찾을 수 없습니다.</p>
        <button type="button" onClick={() => onNavigate('home')}>
          메인으로 돌아가기
        </button>
      </section>
    );
  }

  const isBookable = eventDetail.bookingStatus === 'ON_SALE';
  const scheduleGroups = eventDetail.schedules.reduce<
    Array<{ dateLabel: string; schedules: EventSchedule[] }>
  >((groups, schedule) => {
    const dateLabel = getScheduleDateLabel(schedule.eventDateTime);
    const existingGroup = groups.find((group) => group.dateLabel === dateLabel);

    if (existingGroup) {
      existingGroup.schedules.push(schedule);
      return groups;
    }

    return [...groups, { dateLabel, schedules: [schedule] }];
  }, []);
  const activeScheduleDate = selectedScheduleDate || scheduleGroups[0]?.dateLabel || '';
  const activeSchedules =
    scheduleGroups.find((group) => group.dateLabel === activeScheduleDate)?.schedules || [];

  function selectScheduleDate(dateLabel: string) {
    if (!isBookable) {
      return;
    }

    const firstSchedule = scheduleGroups
      .find((group) => group.dateLabel === dateLabel)
      ?.schedules.find((schedule) => schedule.status === 'ON_SALE');

    setSelectedScheduleDate(dateLabel);
    setSelectedScheduleId(firstSchedule?.eventId || null);
  }

  function toggleSchedule(schedule: EventSchedule) {
    if (!isBookable || schedule.status !== 'ON_SALE') {
      return;
    }

    setSelectedScheduleDate(getScheduleDateLabel(schedule.eventDateTime));
    setSelectedScheduleId((currentScheduleId) =>
      currentScheduleId === schedule.eventId ? null : schedule.eventId,
    );
  }

  async function clickBookingButton() {
    if (!isBookable) {
      return;
    }

    if (selectedScheduleId === null) {
      setIsScheduleAlertOpen(true);
      return;
    }

    if (!isLoggedIn) {
      setIsLoginRequiredAlertOpen(true);
      return;
    }

    const bookingWindow = window.open(
      '',
      'ticksy-booking',
      'width=1180,height=820,menubar=no,toolbar=no,location=no,status=no,scrollbars=yes,resizable=yes',
    );

    if (!bookingWindow) {
      alert('팝업이 차단되었습니다. 브라우저에서 팝업 허용 후 다시 시도해주세요.');
      return;
    }

    writeQueueWindowMessage(bookingWindow, '대기열 등록 중', '예매 대기열에 등록하고 있습니다.');
    setIsQueueEntering(true);
    setQueueEntry(null);

    try {
      bindBookingLogin(window, bookingWindow);
      let queueResponse = await enterBookingQueue(selectedScheduleId);
      if (queueResponse.status === 'SESSION_LIMIT_CONFIRM_REQUIRED') {
        const shouldContinue = window.confirm(
          '이미 이 공연에 접속 중인 예매 세션이 4개입니다. 계속하면 기존 접속 중 하나가 끊길 수 있습니다. 계속하시겠습니까?',
        );

        if (!shouldContinue) {
          bookingWindow.close();
          return;
        }

        queueResponse = await enterBookingQueue(selectedScheduleId, true);
      }

      setQueueEntry(queueResponse);
      saveWaitingToken(selectedScheduleId, queueResponse.token);

      while (queueResponse.status !== 'READY') {
        if (bookingWindow.closed) {
          releaseWaitingToken(selectedScheduleId, queueResponse.token);
          return;
        }

        writeQueueWindowMessage(
          bookingWindow,
          '예매 대기 중',
          `현재 ${queueResponse.rank ?? '-'}번째로 대기 중입니다.`,
          `전체 대기 인원: ${queueResponse.waitingCount ?? '-'}명`,
          true,
        );
        await wait(3000);

        if (bookingWindow.closed) {
          releaseWaitingToken(selectedScheduleId, queueResponse.token);
          return;
        }

        queueResponse = await fetchBookingQueueStatus(selectedScheduleId, queueResponse.token);
        setQueueEntry(queueResponse);
        if (queueResponse.status !== 'READY') {
          saveWaitingToken(selectedScheduleId, queueResponse.token);
        }
      }

      removeSavedWaitingToken(selectedScheduleId);
      saveActiveToken(selectedScheduleId, queueResponse.token, queueResponse.activeTokenExpiresAt);
      releaseActiveTokenWhenWindowCloses(bookingWindow, selectedScheduleId, queueResponse.token);
      writeQueueWindowMessage(bookingWindow, '입장 준비 완료', '좌석 선택 화면으로 이동합니다.');
      bookingWindow.location.replace(
        buildBookingWindowUrl(selectedScheduleId, eventGroupCode, queueResponse.token, queueResponse.activeTokenExpiresAt),
      );
    } catch (error) {
      if (error instanceof SessionExpiredError) {
        bookingWindow.close();
        alert(error.message);
        return;
      }

      const message = error instanceof Error ? error.message : '대기열 등록 중 오류가 발생했습니다.';
      alert(message);
      writeQueueWindowMessage(bookingWindow, '대기열 등록 실패', message);
      removeSavedWaitingToken(selectedScheduleId);
      window.setTimeout(() => bookingWindow.close(), 1500);
    } finally {
      setIsQueueEntering(false);
    }
  }

  async function enterBookingQueue(eventId: number, force = false) {
    const headers: Record<string, string> = {};
    if (force) {
      headers['X-Queue-Force-Enter'] = 'true';
    }

    return request<QueueEntryResponse>(
      `/queue/api/v1/queue/events/${eventId}/enter`,
      {
        method: 'POST',
        headers: Object.keys(headers).length > 0 ? headers : undefined,
      },
    );
  }

  async function fetchBookingQueueStatus(eventId: number, token: string) {
    return request<QueueEntryResponse>(
      `/queue/api/v1/queue/events/${eventId}/status`,
      {
        method: 'GET',
        headers: { 'X-Waiting-Token': token },
      },
    );
  }

  return (
    <section className="event-detail-page">
      <div className="event-detail-header">
        <p>공연 상세</p>
        <h1>{eventDetail.title}</h1>
      </div>

      <article className="event-booking-panel">
        <div className="event-booking-top">
          <div className="event-detail-poster">
            <img src={ticketAssetUrl(eventDetail.posterUrl)} alt={`${eventDetail.title} 포스터`} />
          </div>

          <div className="event-detail-info">
            <h2>공연 정보</h2>
            <dl>
              <div>
                <dt>아티스트</dt>
                <dd>{eventDetail.artistName}</dd>
              </div>
              <div>
                <dt>공연기간</dt>
                <dd>{eventDetail.eventDateRange}</dd>
              </div>
              <div>
                <dt>공연장</dt>
                <dd>{eventDetail.venue}</dd>
              </div>
              <div>
                <dt>주소</dt>
                <dd>{eventDetail.venueAddress}</dd>
              </div>
              <div>
                <dt>공연시간</dt>
                <dd>{eventDetail.runningMinutes}분</dd>
              </div>
              <div>
                <dt>관람등급</dt>
                <dd>{eventDetail.ageLimit === 0 ? '전체 관람가' : `${eventDetail.ageLimit}세 이상`}</dd>
              </div>
            </dl>
          </div>
        </div>

        <div className="event-schedule-box">
          <div className="event-schedule-picker">
            <div className="event-schedule-column">
              <strong className="event-schedule-column-title">공연 날짜</strong>
              <div className="event-schedule-date-list" aria-label="공연 날짜 선택">
                {scheduleGroups.map((group) => (
                  <button
                    className={activeScheduleDate === group.dateLabel ? 'selected' : ''}
                    disabled={!isBookable}
                    type="button"
                    key={group.dateLabel}
                    onClick={() => selectScheduleDate(group.dateLabel)}
                  >
                    {group.dateLabel}
                  </button>
                ))}
              </div>
            </div>
            <div className="event-schedule-column">
              <strong className="event-schedule-column-title">시간</strong>
              <div className="event-schedule-time-list" aria-label="공연 시간 선택">
                {activeSchedules.map((schedule) => (
                  <button
                    className={selectedScheduleId === schedule.eventId ? 'selected' : ''}
                    disabled={!isBookable || schedule.status !== 'ON_SALE'}
                    type="button"
                    key={schedule.eventId}
                    onClick={() => toggleSchedule(schedule)}
                  >
                    <span>{getScheduleTimeLabel(schedule.eventDateTime)}</span>
                  </button>
                ))}
              </div>
            </div>
            <div className="event-schedule-column">
              <strong className="event-schedule-column-title">좌석 가격 정보</strong>
              <div className="event-seat-price-list">
                {selectedScheduleId === null && (
                  <p>시간을 선택하면 가격 정보가 표시됩니다.</p>
                )}
                {eventDetail.schedules.map((schedule) => {
                  const seatPrices = getDistinctSeatPrices(schedule.seatPrices);
                  const isSelected = schedule.eventId === selectedScheduleId;

                  return (
                    <div
                      className={isSelected ? 'event-seat-price-panel active' : 'event-seat-price-panel'}
                      key={schedule.eventId}
                      hidden={!isSelected}
                    >
                      {seatPrices.length > 0 ? (
                        seatPrices.map((seatPrice) => (
                          <div
                            className="event-seat-price-item"
                            key={`${schedule.eventId}-${seatPrice.grade}`}
                          >
                            <span>{getSeatGradeLabel(seatPrice.grade)}</span>
                            <strong>{seatPrice.price.toLocaleString()}원</strong>
                          </div>
                        ))
                      ) : (
                        <p>좌석 가격 정보가 없습니다.</p>
                      )}
                    </div>
                  );
                })}
              </div>
            </div>
          </div>
        </div>

        <div className="event-booking-action-row">
          <button
            className={isBookable ? 'booking-action-button' : 'booking-action-button disabled'}
            disabled={!isBookable}
            type="button"
            onClick={clickBookingButton}
          >
            {eventDetail.bookingMessage}
          </button>
        </div>
      </article>

      <EventDescription description={eventDetail.description} posterUrl={eventDetail.posterUrl} />

      {isScheduleAlertOpen && (
        <div className="signup-alert-backdrop" role="alertdialog" aria-modal="true">
          <div className="signup-alert booking-alert">
            <strong>회차를 선택해 주세요.</strong>
            <p>예매를 진행하려면 먼저 공연 회차를 선택해야 합니다.</p>
            <button type="button" onClick={() => setIsScheduleAlertOpen(false)}>
              확인
            </button>
          </div>
        </div>
      )}

      {isLoginRequiredAlertOpen && (
        <div className="signup-alert-backdrop" role="alertdialog" aria-modal="true">
          <div className="signup-alert booking-alert booking-login-alert">
            <strong>로그인이 필요한 작업입니다.</strong>
            <p>로그인 하시겠습니까?</p>
            <div className="booking-alert-actions">
              <button type="button" onClick={() => setIsLoginRequiredAlertOpen(false)}>
                취소
              </button>
              <button
                type="button"
                onClick={() => {
                  setIsLoginRequiredAlertOpen(false);
                  onNavigate('login');
                }}
              >
                확인
              </button>
            </div>
          </div>
        </div>
      )}
    </section>
  );
}

function BookingWindowPage() {
  const sideLayoutDragRef = useRef({
    isDragging: false,
    startX: 0,
    startY: 0,
    lastX: 0,
    lastY: 0,
    suppressClick: false,
  });
  const [eventGroupCode] = useState(() => getBookingEventGroupCodeFromLocation());
  const [selectedScheduleId, setSelectedScheduleId] = useState(() => getBookingEventIdFromLocation());
  const [activeToken] = useState(() => getBookingActiveTokenFromLocation());
  const [activeTokenExpiresAt] = useState(() => getBookingActiveTokenExpiresAtFromLocation());
  const [activeTokenRemainingSeconds, setActiveTokenRemainingSeconds] = useState<number | null>(null);
  const [seatHoldExpiresAt, setSeatHoldExpiresAt] = useState<string | null>(null);
  const [checkoutRemainingSeconds, setCheckoutRemainingSeconds] = useState<number | null>(null);
  const [eventDetail, setEventDetail] = useState<EventDetail | null>(null);
  const [areas, setAreas] = useState<AreaResponse[]>([]);
  const [layoutSvgText, setLayoutSvgText] = useState('');
  const [captchaChallenge, setCaptchaChallenge] = useState<BookingCaptchaChallenge | null>(null);
  const captchaApprovedSchedule = useRef<number | null>(null);
  const [selectedAreaId, setSelectedAreaId] = useState<number | null>(null);
  const [seats, setSeats] = useState<SeatResponse[]>([]);
  const [selectedSeatIds, setSelectedSeatIds] = useState<number[]>([]);
  const [checkoutStep, setCheckoutStep] = useState<'SEAT' | 'PRICE' | 'PAYMENT'>('SEAT');
  const [checkoutPrepare, setCheckoutPrepare] = useState<CheckoutPrepareResponse | null>(null);
  const [userCoupons, setUserCoupons] = useState<UserCouponResponse[]>([]);
  const [selectedUserCouponId, setSelectedUserCouponId] = useState<number | null>(null);
  const [couponDiscountAmount, setCouponDiscountAmount] = useState(0);
  const [couponMessage, setCouponMessage] = useState('');
  const [checkoutFees, setCheckoutFees] = useState<CheckoutFeeResponse>({
    reservationFeePerTicket: 4000,
    deliveryFee: 3200,
  });
  const [deliveryMethod, setDeliveryMethod] = useState<BookingDeliveryMethod>('PICKUP');
  const [paymentMethod, setPaymentMethod] = useState<BookingPaymentMethod>('BANK_TRANSFER');
  const [bankCompany, setBankCompany] = useState<BankCompany | ''>('');
  const [completedPayment, setCompletedPayment] = useState<BookingPaymentResponse | null>(null);
  const [completedReservationSeats, setCompletedReservationSeats] = useState<SeatResponse[] | null>(null);
  const [cardPayment, setCardPayment] = useState<BookingPaymentResponse | null>(() => {
    const saved = savedCardCheckout(activeToken);
    return saved;
  });
  const [paymentExpiresAt, setPaymentExpiresAt] = useState<string | null>(() =>
    savedCardCheckout(activeToken)?.expiresAt ?? null,
  );
  const [isPaymentSubmitting, setIsPaymentSubmitting] = useState(false);
  const paymentSubmittingRef = useRef(false);
  const [ordererInfo, setOrdererInfo] = useState<BookingOrdererInfo>({
    name: '',
    phoneNumber: '',
    email: '',
  });
  const [deliveryInfo, setDeliveryInfo] = useState<BookingDeliveryInfo>({
    recipientName: '',
    recipientPhone: '',
    zipCode: '',
    address: '',
    detailAddress: '',
    deliveryMessage: '',
  });
  const [isDeliverySameAsOrderer, setIsDeliverySameAsOrderer] = useState(true);
  const [isTermsAgreed, setIsTermsAgreed] = useState(false);
  const [isPaymentInfoLoading, setIsPaymentInfoLoading] = useState(false);
  const [isCheckoutPreparing, setIsCheckoutPreparing] = useState(false);
  const occupiedSeatsRef = useRef<SeatOccupyResponse | null>(null);
  const checkoutPreparingRef = useRef(false);
  const seatRequestRef = useRef<AbortController | null>(null);
  const [bookingLoadError, setBookingLoadError] = useState('');
  const [bookingReloadCount, setBookingReloadCount] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [isSeatLoading, setIsSeatLoading] = useState(false);
  const [sideLayoutScale, setSideLayoutScale] = useState(1);
  const [sideLayoutPan, setSideLayoutPan] = useState({ x: 0, y: 0 });

  const selectedArea = areas.find((area) => area.areaId === selectedAreaId) || null;
  const selectedSchedule = eventDetail?.schedules.find((schedule) => schedule.eventId === selectedScheduleId) || null;
  const selectedSeats = seats.filter((seat) => selectedSeatIds.includes(seat.seatId));
  const selectedSeatAmount = selectedSeats.reduce((sum, seat) => sum + seat.price, 0);
  const reservationFeeAmount = checkoutFees.reservationFeePerTicket * selectedSeats.length;
  const deliveryFeeAmount = deliveryMethod === 'DELIVERY' ? checkoutFees.deliveryFee : 0;
  const basePaymentAmount = Math.max(0, selectedSeatAmount - couponDiscountAmount);
  const finalPaymentAmount = basePaymentAmount + reservationFeeAmount + deliveryFeeAmount;
  const layoutMarkup = useMemo(
    () => buildBookingLayoutSvg(layoutSvgText, areas, selectedAreaId),
    [layoutSvgText, areas, selectedAreaId],
  );
  const areaPrices = getDistinctAreaPrices(areas);
  const sideLayoutStyle = {
    '--layout-scale': sideLayoutScale,
    '--layout-x': `${sideLayoutPan.x}px`,
    '--layout-y': `${sideLayoutPan.y}px`,
  } as CSSProperties;
  const checkoutExpiresAt = paymentExpiresAt || seatHoldExpiresAt;
  const displayedRemainingSeconds = checkoutStep === 'SEAT'
    ? activeTokenRemainingSeconds
    : checkoutRemainingSeconds;

  useEffect(() => {
    if (selectedScheduleId && activeToken) {
      saveActiveToken(selectedScheduleId, activeToken, activeTokenExpiresAt);
    }
  }, [activeToken, activeTokenExpiresAt, selectedScheduleId]);

  useEffect(() => {
    if (!activeTokenExpiresAt || completedPayment) {
      setActiveTokenRemainingSeconds(null);
      return undefined;
    }

    const expiresAtMillis = Date.parse(activeTokenExpiresAt);
    if (Number.isNaN(expiresAtMillis)) {
      setActiveTokenRemainingSeconds(null);
      return undefined;
    }

    function syncRemainingSeconds() {
      setActiveTokenRemainingSeconds(Math.max(0, Math.ceil((expiresAtMillis - Date.now()) / 1000)));
    }

    syncRemainingSeconds();
    const timer = window.setInterval(syncRemainingSeconds, 1000);
    return () => window.clearInterval(timer);
  }, [activeTokenExpiresAt, completedPayment]);

  useEffect(() => {
    if (!checkoutExpiresAt || completedPayment) {
      setCheckoutRemainingSeconds(null);
      return undefined;
    }

    const expiresAtMillis = Date.parse(checkoutExpiresAt.replace(' ', 'T'));
    if (Number.isNaN(expiresAtMillis)) {
      setCheckoutRemainingSeconds(null);
      return undefined;
    }

    function syncRemainingSeconds() {
      setCheckoutRemainingSeconds(Math.max(0, Math.ceil((expiresAtMillis - Date.now()) / 1000)));
    }

    syncRemainingSeconds();
    const timer = window.setInterval(syncRemainingSeconds, 1000);
    return () => window.clearInterval(timer);
  }, [checkoutExpiresAt, completedPayment]);

  // 새로고침도 unload를 발생시키므로 여기서 active-token을 반환하지 않는다.
  // 예매 완료 시 반환하며, 그 외에는 서버 TTL로 정리한다.

  useEffect(() => {
    if (!isDeliverySameAsOrderer) {
      return;
    }

    setDeliveryInfo((currentInfo) => ({
      ...currentInfo,
      recipientName: ordererInfo.name,
      recipientPhone: ordererInfo.phoneNumber,
    }));
  }, [isDeliverySameAsOrderer, ordererInfo.name, ordererInfo.phoneNumber]);

  useEffect(() => {
    async function loadEventSchedules() {
      if (!eventGroupCode) {
        return;
      }

      try {
        const detail = await request<EventDetail>(
          `/ticket/api/v1/event/select/group/${encodeURIComponent(eventGroupCode)}`,
          { method: 'GET' },
        );

        setEventDetail(detail);

        if (!selectedScheduleId) {
          const firstOnSaleSchedule = detail.schedules.find((schedule) => schedule.status === 'ON_SALE');
          setSelectedScheduleId(firstOnSaleSchedule?.eventId || detail.schedules[0]?.eventId || 0);
        }
      } catch {
        setEventDetail(null);
      }
    }

    loadEventSchedules();
  }, [eventGroupCode, selectedScheduleId, bookingReloadCount]);

  useEffect(() => {
    const controller = new AbortController();
    async function loadBookingData() {
      if (!selectedScheduleId) {
        alert('예매할 공연 회차 정보가 없습니다.');
        setIsLoading(false);
        return;
      }

      setIsLoading(true);
      setIsSeatLoading(false);
      setBookingLoadError('');
      setCaptchaChallenge(null);
      setAreas([]);
      setLayoutSvgText('');
      setSelectedAreaId(null);
      setSeats([]);
      setSelectedSeatIds([]);
      resetCheckoutState();

      try {
        const headers = { 'X-Active-Token': activeToken };
        if (captchaApprovedSchedule.current !== selectedScheduleId && !savedCardCheckout(activeToken)) {
          const challenge = await request<BookingCaptchaChallenge | undefined>(
            `/ticket/api/v1/captcha/events/${selectedScheduleId}/challenge`,
            { method: 'POST', headers, signal: controller.signal },
          );
          if (controller.signal.aborted) return;
          if (challenge) {
            setCaptchaChallenge(challenge);
            return;
          }
          captchaApprovedSchedule.current = selectedScheduleId;
        }

        const [areaResponse, layoutResponse] = await Promise.all([
          request<PageResponse<AreaResponse>>(
            `/ticket/api/v1/area/select?eventId=${selectedScheduleId}&page=0&size=500&sort=areaId-asc`,
            {
              method: 'GET',
              headers,
              signal: controller.signal,
            },
          ),
          request<EventLayoutResponse | undefined>(
            `/ticket/api/v1/area/layout/event/${selectedScheduleId}`,
            {
              method: 'GET',
              headers,
              signal: controller.signal,
            },
          ),
        ]);

        if (!controller.signal.aborted) {
          setAreas(areaResponse.content || []);
          setLayoutSvgText(layoutResponse?.svgText || '');
        }
      } catch (error) {
        if (controller.signal.aborted) return;
        if (error instanceof SessionExpiredError || error instanceof ActiveTokenExpiredError) {
          setBookingLoadError(error.message);
          handleBookingSessionExpiration(error);
          return;
        }

        const message = bookingErrorMessage(error, '좌석 정보를 불러오지 못했습니다.');
        setBookingLoadError(message);
        alert(message);
      } finally {
        if (!controller.signal.aborted) setIsLoading(false);
      }
    }

    loadBookingData();
    return () => {
      controller.abort();
      seatRequestRef.current?.abort();
    };
  }, [activeToken, selectedScheduleId, bookingReloadCount]);

  function changeSchedule(schedule: EventSchedule) {
    if (schedule.eventId === selectedScheduleId || schedule.status !== 'ON_SALE') {
      return;
    }

    const bookingUrl = new URL(window.location.href);
    bookingUrl.searchParams.set('eventId', String(schedule.eventId));
    window.history.replaceState({ page: 'bookingWindow', eventId: schedule.eventId }, '', `${bookingUrl.pathname}${bookingUrl.search}${bookingUrl.hash}`);
    setSelectedScheduleId(schedule.eventId);
  }

  function showFullLayout() {
    seatRequestRef.current?.abort();
    setIsSeatLoading(false);
    setSelectedAreaId(null);
    setSeats([]);
    setSelectedSeatIds([]);
    resetCheckoutState();
  }

  function selectAreaByElement(target: EventTarget | null) {
    const areaElement = target instanceof Element
      ? target.closest<HTMLElement>('[data-area-id]')
      : null;
    const areaId = Number(areaElement?.dataset.areaId);
    const area = areas.find((currentArea) => currentArea.areaId === areaId);

    if (area) {
      selectArea(area);
    }
  }

  function clickLayout(event: ReactMouseEvent<HTMLDivElement>) {
    if (sideLayoutDragRef.current.suppressClick) {
      sideLayoutDragRef.current.suppressClick = false;
      return;
    }

    selectAreaByElement(event.target);
  }

  function pressLayoutKey(event: ReactKeyboardEvent<HTMLDivElement>) {
    if (event.key !== 'Enter' && event.key !== ' ') {
      return;
    }

    event.preventDefault();
    selectAreaByElement(event.target);
  }

  function zoomSideLayout(nextScale: number) {
    setSideLayoutScale(Math.min(2.4, Math.max(0.7, nextScale)));
  }

  function startSideLayoutDrag(event: ReactMouseEvent<HTMLDivElement>) {
    sideLayoutDragRef.current = {
      isDragging: true,
      startX: event.clientX,
      startY: event.clientY,
      lastX: event.clientX,
      lastY: event.clientY,
      suppressClick: false,
    };
  }

  function dragSideLayout(event: ReactMouseEvent<HTMLDivElement>) {
    if (!sideLayoutDragRef.current.isDragging) {
      return;
    }

    const nextX = event.clientX - sideLayoutDragRef.current.lastX;
    const nextY = event.clientY - sideLayoutDragRef.current.lastY;

    const totalX = event.clientX - sideLayoutDragRef.current.startX;
    const totalY = event.clientY - sideLayoutDragRef.current.startY;

    if (Math.abs(totalX) > 8 || Math.abs(totalY) > 8) {
      sideLayoutDragRef.current.suppressClick = true;
    }

    sideLayoutDragRef.current.lastX = event.clientX;
    sideLayoutDragRef.current.lastY = event.clientY;
    setSideLayoutPan((currentPan) => ({
      x: currentPan.x + nextX,
      y: currentPan.y + nextY,
    }));
  }

  function stopSideLayoutDrag() {
    sideLayoutDragRef.current.isDragging = false;
  }

  function cancelSideLayoutDrag() {
    sideLayoutDragRef.current.isDragging = false;
    sideLayoutDragRef.current.suppressClick = false;
  }

  async function selectArea(area: AreaResponse, resetCheckout = true) {
    seatRequestRef.current?.abort();
    const controller = new AbortController();
    seatRequestRef.current = controller;
    setSelectedAreaId(area.areaId);
    setSelectedSeatIds([]);
    if (resetCheckout) {
      resetCheckoutState();
    }
    setIsSeatLoading(true);

    try {
      const seatResponse = await request<PageResponse<SeatResponse>>(
        `/ticket/api/v1/seat/select?eventId=${selectedScheduleId}&areaId=${area.areaId}&page=0&size=10000&sort=seatRow-asc&sort=seatCol-asc`,
        {
          method: 'GET',
          signal: controller.signal,
          headers: { 'X-Active-Token': activeToken },
        },
      );

      if (!controller.signal.aborted) setSeats(seatResponse.content || []);
    } catch (error) {
      if (controller.signal.aborted) return;
      setSeats([]);
      if (error instanceof SessionExpiredError || error instanceof ActiveTokenExpiredError) {
        handleBookingSessionExpiration(error);
        return;
      }

      alert(bookingErrorMessage(error, '좌석 정보를 불러오지 못했습니다.'));
    } finally {
      if (!controller.signal.aborted) {
        seatRequestRef.current = null;
        setIsSeatLoading(false);
      }
    }
  }

  function toggleSeat(seat: SeatResponse) {
    if (!isSeatAvailable(seat)) {
      return;
    }

    resetCheckoutState();
    setSelectedSeatIds((currentSeatIds) =>
      currentSeatIds.includes(seat.seatId)
        ? currentSeatIds.filter((seatId) => seatId !== seat.seatId)
        : [...currentSeatIds, seat.seatId],
    );
  }

  function resetCheckoutState() {
    setCheckoutStep('SEAT');
    setCheckoutPrepare(null);
    setUserCoupons([]);
    setSelectedUserCouponId(null);
    setCouponDiscountAmount(0);
    setCouponMessage('');
    setDeliveryMethod('PICKUP');
    setPaymentMethod('BANK_TRANSFER');
    setBankCompany('');
    setIsDeliverySameAsOrderer(true);
    setIsTermsAgreed(false);
  }

  function bookingErrorMessage(error: unknown, fallbackMessage: string) {
    if (error instanceof ApiRequestError || error instanceof SessionExpiredError) {
      return error.message || fallbackMessage;
    }

    return error instanceof Error ? error.message : fallbackMessage;
  }

  function handleBookingSessionExpiration(error: SessionExpiredError | ActiveTokenExpiredError) {
    // 로그인 세션 만료 안내는 App에서 표시한다.
    if (error instanceof ActiveTokenExpiredError) {
      window.alert({ message: error.message, closeWindowOnConfirm: true });
    }
  }

  useEffect(() => {
    if (
      checkoutStep !== 'SEAT'
      || activeTokenRemainingSeconds !== 0
      || completedPayment
      || cardPayment
      || isPaymentSubmitting
    ) {
      return;
    }

    handleBookingSessionExpiration(new ActiveTokenExpiredError());
  }, [activeTokenRemainingSeconds, checkoutStep, completedPayment, cardPayment, isPaymentSubmitting]);

  function selectedSeatInfoList() {
    return selectedSeats.map((seat) => ({
      id: seat.seatId,
      zone: seat.zone,
      row: seat.seatRow,
      col: seat.seatCol,
    }));
  }

  async function prepareCheckout() {
    if (!selectedScheduleId || selectedSeatIds.length === 0 || checkoutPreparingRef.current) {
      return;
    }

    checkoutPreparingRef.current = true;
    setIsCheckoutPreparing(true);

    try {
      const seatInfoList = selectedSeatInfoList();
      const previousOccupation = occupiedSeatsRef.current;
      const canReuseOccupation = previousOccupation?.eventId === selectedScheduleId
        && Date.parse(previousOccupation.expiresAt.replace(' ', 'T')) > Date.now()
        && previousOccupation.seats.length === seatInfoList.length
        && previousOccupation.seats.every((seat) => seatInfoList.some((selected) => selected.id === seat.id));
      // prepare 통신 실패 후에는 확보한 좌석을 중복 선점하지 않고 같은 주문으로 재시도한다.
      const occupyResult = canReuseOccupation ? previousOccupation : await request<SeatOccupyResponse>('/ticket/api/v1/seat/occupy', {
        method: 'POST',
        headers: { 'X-Active-Token': activeToken },
        body: JSON.stringify({
          eventId: selectedScheduleId,
          seats: seatInfoList,
          maxTicketsPerPerson: eventDetail?.maxTicketsPerPerson,
          eventGroupCode,
          ticketLimitScope: eventDetail?.ticketLimitScope,
        }),
      });

      occupiedSeatsRef.current = occupyResult;
      // 새 좌석 선점으로 체크아웃을 시작하면 이전 결제 건의 제한시간 대신
      // 이번 선점 응답의 expiresAt부터 다시 카운트다운한다.
      setPaymentExpiresAt(null);
      setSeatHoldExpiresAt(occupyResult.expiresAt);

      const prepareResult = await request<CheckoutPrepareResponse>('/ticket/api/v1/checkout/prepare', {
        method: 'POST',
        headers: { 'X-Active-Token': activeToken },
        body: JSON.stringify({
          eventId: selectedScheduleId,
          orderId: occupyResult.orderId,
          seats: occupyResult.seats,
        }),
      });

      let coupons: UserCouponResponse[] = [];
      try {
        coupons = await request<UserCouponResponse[]>('/ticket/api/v1/coupon/me', { method: 'GET' });
      } catch {
        coupons = [];
      }

      setSeatHoldExpiresAt(prepareResult.expiresAt);
      setCheckoutPrepare(prepareResult);
      setUserCoupons(coupons.filter((coupon) => coupon.status === 'ISSUED'));
      setSelectedUserCouponId(null);
      setCouponDiscountAmount(0);
      setCouponMessage('');
      setCheckoutStep('PRICE');
    } catch (error) {
      if (error instanceof SessionExpiredError || error instanceof ActiveTokenExpiredError) {
        handleBookingSessionExpiration(error);
        return;
      }

      if (error instanceof ApiRequestError && error.code === 'SEAT_ALREADY_OCCUPIED' && selectedArea) {
        await selectArea(selectedArea);
      }

      if (error instanceof ApiRequestError && error.code === 'CAPTCHA_REQUIRED') {
        window.alert({ message: error.message, closeWindowOnConfirm: true });
        return;
      }

      alert(bookingErrorMessage(error, '예매 준비에 실패했습니다.'));
    } finally {
      checkoutPreparingRef.current = false;
      setIsCheckoutPreparing(false);
    }
  }

  async function selectCoupon(userCouponId: number | null) {
    setSelectedUserCouponId(userCouponId);
    setCouponDiscountAmount(0);
    setCouponMessage('');

    if (!userCouponId || selectedSeatAmount <= 0) {
      return;
    }

    try {
      const availability = await request<CouponAvailabilityResponse>('/ticket/api/v1/coupon/available', {
        method: 'POST',
        body: JSON.stringify({
          userCouponId,
          orderAmount: selectedSeatAmount,
        }),
      });

      if (!availability.available) {
        setSelectedUserCouponId(null);
        alert(availability.reason || '사용할 수 없는 쿠폰입니다.');
        return;
      }

      setCouponDiscountAmount(availability.discountAmount || 0);
      setCouponMessage(`${(availability.discountAmount || 0).toLocaleString()}원 할인이 적용됩니다.`);
    } catch (error) {
      setSelectedUserCouponId(null);
      if (error instanceof SessionExpiredError || error instanceof ActiveTokenExpiredError) {
        handleBookingSessionExpiration(error);
        return;
      }

      alert(bookingErrorMessage(error, '쿠폰 확인에 실패했습니다.'));
    }
  }

  async function goNextCheckoutStep() {
    if (paymentSubmittingRef.current) return;
    if (checkoutStep === 'PRICE') {
      const loaded = await loadPaymentStepInfo();
      if (loaded) {
        setCheckoutStep('PAYMENT');
      }
      return;
    }

    if (paymentMethod === 'BANK_TRANSFER' && !bankCompany) {
      alert('입금 은행을 선택해주세요.');
      return;
    }

    if (!isTermsAgreed) {
      alert('예매자 동의 항목을 확인해주세요.');
      return;
    }

    if (!checkoutPrepare?.prepared) {
      alert('좌석 선택부터 다시 진행해주세요.');
      return;
    }
    const delivery = deliveryMethod === 'DELIVERY' ? {
      ...deliveryInfo,
      recipientName: (isDeliverySameAsOrderer ? ordererInfo.name : deliveryInfo.recipientName).trim(),
      recipientPhone: (isDeliverySameAsOrderer ? ordererInfo.phoneNumber : deliveryInfo.recipientPhone).trim(),
      zipCode: deliveryInfo.zipCode.trim(),
      address: deliveryInfo.address.trim(),
    } : null;
    if (delivery && (!delivery.recipientName || !delivery.recipientPhone || !delivery.zipCode || !delivery.address)) {
      alert('받는 사람, 연락처, 우편번호, 주소를 모두 입력해주세요.');
      return;
    }

    paymentSubmittingRef.current = true;
    setIsPaymentSubmitting(true);
    try {
      // 카드 결제는 READY 응답 후 카드 입력창에서 승인하고, 무통장은 계좌 발급까지 진행한다.
      const payment = await request<BookingPaymentResponse>('/ticket/api/v1/checkout/confirm', {
        method: 'POST',
        headers: { 'X-Active-Token': activeToken },
        body: JSON.stringify({
          orderId: checkoutPrepare.orderId,
          eventId: checkoutPrepare.eventId,
          seats: checkoutPrepare.seats,
          idempotencyKey: checkoutPrepare.idempotencyKey,
          userCouponId: selectedUserCouponId,
          delivery,
          paymentMethod,
          bankCode: paymentMethod === 'BANK_TRANSFER' ? bankCompany : null,
        }),
      });
      const paymentWithSelectedSeats: BookingPaymentResponse = {
        ...payment,
        selectedSeats: selectedSeats.map((seat) => ({ ...seat })),
      };
      setPaymentExpiresAt(payment.expiresAt);
      if (payment.method === 'CREDIT_CARD') {
        if (payment.status === 'PAID') {
          setCompletedPayment(paymentWithSelectedSeats);
          sessionStorage.setItem(`ticksy.card-checkout:${activeToken}`, JSON.stringify(paymentWithSelectedSeats));
          releaseActiveToken(selectedScheduleId, activeToken);
        } else if (payment.status === 'READY') {
          sessionStorage.setItem(`ticksy.card-checkout:${activeToken}`, JSON.stringify(paymentWithSelectedSeats));
          setCardPayment(paymentWithSelectedSeats);
        } else {
          throw new Error('카드 결제를 진행할 수 없는 상태입니다. 예매 내역을 확인해주세요.');
        }
        return;
      }
      if (!['WAITING_DEPOSIT', 'PAID'].includes(payment.status) || !payment.bankName || !payment.accountNumber || !payment.expiresAt) {
        throw new Error('가상계좌 발급 정보를 확인하지 못했습니다. 다시 시도해주세요.');
      }
      setCompletedPayment(paymentWithSelectedSeats);
      releaseActiveToken(selectedScheduleId, activeToken);
    } catch (error) {
      if (error instanceof SessionExpiredError || error instanceof ActiveTokenExpiredError) {
        handleBookingSessionExpiration(error);
      } else {
        alert(bookingErrorMessage(error, '결제 준비에 실패했습니다. 다시 시도해주세요.'));
      }
    } finally {
      paymentSubmittingRef.current = false;
      setIsPaymentSubmitting(false);
    }
  }

  function backToSeatSelection() {
    if (checkoutStep === 'PAYMENT') {
      setCheckoutStep('PRICE');
      return;
    }

    if (selectedArea) {
      void selectArea(selectedArea);
      return;
    }

    resetCheckoutState();
    setSelectedSeatIds([]);
  }

  async function loadPaymentStepInfo() {
    setIsPaymentInfoLoading(true);

    try {
      const [feeResponse, userResponse, addressResponse] = await Promise.all([
        request<CheckoutFeeResponse>('/ticket/api/v1/checkout/fees', { method: 'GET' }),
        request<UserInfoResponse>('/user/api/v1/select/me', { method: 'GET' }),
        request<PageResponse<UserAddressResponse>>('/user/api/v1/address/select/me', {
          method: 'POST',
          body: JSON.stringify({
            page: 0,
            size: 20,
          }),
        }),
      ]);

      setCheckoutFees({
        reservationFeePerTicket: feeResponse.reservationFeePerTicket ?? 4000,
        deliveryFee: feeResponse.deliveryFee ?? 3200,
      });

      setOrdererInfo({
        name: userResponse.name || '',
        phoneNumber: userResponse.phoneNumber || '',
        email: userResponse.email || '',
      });

      const defaultAddress = (addressResponse.content || []).find((address) => address.defaultAddress)
        || addressResponse.content?.[0]
        || null;

      setDeliveryInfo({
        recipientName: userResponse.name || '',
        recipientPhone: userResponse.phoneNumber || '',
        zipCode: defaultAddress?.zipCode || '',
        address: defaultAddress?.address || userResponse.address || '',
        detailAddress: defaultAddress?.detailAddress || '',
        deliveryMessage: '',
      });
      setIsDeliverySameAsOrderer(true);
      return true;
    } catch (error) {
      if (error instanceof SessionExpiredError || error instanceof ActiveTokenExpiredError) {
        handleBookingSessionExpiration(error);
        return false;
      }

      alert(bookingErrorMessage(error, '결제 정보를 불러오지 못했습니다.'));
      return false;
    } finally {
      setIsPaymentInfoLoading(false);
    }
  }

  function completeCardPayment(result: CardApprovalResponse) {
    if (!cardPayment) return;
    const completed: BookingPaymentResponse = {
      ...cardPayment,
      status: 'PAID',
      cardCompany: result.cardCompany,
      maskedCardNumber: result.maskedCardNumber,
    };
    sessionStorage.setItem(`ticksy.card-checkout:${activeToken}`, JSON.stringify(completed));
    setCompletedPayment(completed);
    setCardPayment(null);
    releaseActiveToken(selectedScheduleId, activeToken);
  }

  function closeCardPayment() {
    if (cardPayment) sessionStorage.removeItem(`ticksy.card-attempt:${cardPayment.paymentNo}`);
    sessionStorage.removeItem(`ticksy.card-checkout:${activeToken}`);
    setCardPayment(null);
  }

  useEffect(() => {
    if (!completedPayment) {
      setCompletedReservationSeats(null);
      return undefined;
    }

    let disposed = false;
    request<ReservationTicketResponse[]>(
      `/ticket/api/v1/ticket/reservation/${completedPayment.reservationId}`,
      { method: 'GET' },
    ).then((tickets) => {
      if (disposed) return;
      setCompletedReservationSeats(tickets.map((ticket) => ({
        seatId: ticket.seatId,
        zone: ticket.zone,
        seatRow: ticket.seatRow,
        seatCol: ticket.seatCol,
        seatName: ticket.seatName,
        grade: ticket.grade as SeatResponse['grade'],
        price: ticket.price,
        status: ticket.status,
        eventId: selectedScheduleId,
        areaId: 0,
      })));
    }).catch(() => {
      // 조회가 일시적으로 실패하면 결제 직전에 저장한 좌석 정보로 표시한다.
    });

    return () => { disposed = true; };
  }, [completedPayment, selectedScheduleId]);

  if (completedPayment) {
    return (
      <section className="booking-window-page">
        <header className="booking-window-header"><strong>Tickey 티켓 예매</strong></header>
        <main className="booking-complete-panel">
          <BookingCheckoutStepper currentStep="COMPLETE" />
          <div className="booking-checkout-header">
            <h1>{completedPayment.status === 'PAID' ? '결제와 예매가 완료되었습니다' : '예매 신청이 완료되었습니다'}</h1>
            <p>{completedPayment.method === 'CREDIT_CARD' ? '카드 결제가 정상적으로 처리되었습니다. 예매 내역을 확인해주세요.' : completedPayment.status === 'PAID' ? '입금이 확인되어 예매가 완료되었습니다. 예매 내역을 확인해주세요.' : '현재 입금 대기 중입니다. 아래 계좌로 입금 기한 내에 정확한 금액을 입금해주세요.'}</p>
          </div>
          <section className="booking-payment-card">
            <h2>{completedPayment.method === 'CREDIT_CARD' ? '카드 결제 정보' : '무통장 입금 정보'}</h2>
            <dl className="booking-deposit-details">
              <div><dt>예매 번호</dt><dd>{completedPayment.reservationId}</dd></div>
              <div><dt>결제 번호</dt><dd>{completedPayment.paymentNo}</dd></div>
              {completedPayment.method === 'CREDIT_CARD' ? <>
                <div><dt>결제 수단</dt><dd>{CARD_COMPANIES.find((card) => card.code === completedPayment.cardCompany)?.name || '신용카드'}</dd></div>
                {completedPayment.maskedCardNumber && <div><dt>카드 번호</dt><dd>{completedPayment.maskedCardNumber}</dd></div>}
                <div><dt>결제 금액</dt><dd><strong>{completedPayment.amount.toLocaleString()}원</strong></dd></div>
              </> : <>
              <div><dt>입금 은행</dt><dd>{completedPayment.bankName}</dd></div>
              <div><dt>계좌번호</dt><dd><BookingAccountNumber accountNumber={completedPayment.accountNumber} /></dd></div>
              <div><dt>입금 금액</dt><dd><strong>{completedPayment.amount.toLocaleString()}원</strong></dd></div>
              {completedPayment.status === 'WAITING_DEPOSIT' && <div><dt>입금 기한 (한국시간)</dt><dd>{completedPayment.expiresAt?.replace('T', ' ')}</dd></div>}
              </>}
            </dl>
            {completedPayment.method === 'BANK_TRANSFER' && completedPayment.status === 'WAITING_DEPOSIT' && <p>기한 내 입금하지 않으면 예매가 자동 취소됩니다.</p>}
          </section>
          <section className="booking-payment-card">
            <h2>{eventDetail?.title}</h2>
            <BookingCheckoutSelectionInfo
              selectedSchedule={selectedSchedule}
              selectedSeats={completedReservationSeats ?? completedPayment.selectedSeats ?? selectedSeats}
            />
            <p>수령 방법: {deliveryMethod === 'DELIVERY' ? '배송' : '현장 수령'}</p>
          </section>
          <button className="booking-next-button" type="button" onClick={() => window.close()}>창 닫기</button>
        </main>
      </section>
    );
  }

  return (
    <section className="booking-window-page">
      <header className="booking-window-header">
        <strong>Tickey 티켓 예매</strong>
        <div className="booking-window-header-meta">
          <span>{eventDetail?.title || '좌석 선택'}</span>
          <em
            className={[
              displayedRemainingSeconds !== null && displayedRemainingSeconds <= 300 ? 'warning' : '',
              displayedRemainingSeconds === 0 ? 'expired' : '',
            ].filter(Boolean).join(' ')}
          >
            남은 시간 {formatRemainingTime(displayedRemainingSeconds)}
          </em>
        </div>
      </header>

      {captchaChallenge && activeTokenRemainingSeconds !== 0 && (
        <BookingCaptchaDialog
          key={captchaChallenge.challengeId}
          initialChallenge={captchaChallenge}
          eventId={selectedScheduleId}
          activeToken={activeToken}
          request={request}
          onPassed={() => {
            captchaApprovedSchedule.current = selectedScheduleId;
            setCaptchaChallenge(null);
            setBookingReloadCount((count) => count + 1);
          }}
          onCancel={() => {
            releaseActiveToken(selectedScheduleId, activeToken);
            window.close();
          }}
          onSessionExpired={(error) => {
            setCaptchaChallenge(null);
            handleBookingSessionExpiration(error);
          }}
        />
      )}

      {cardPayment && (
        <CardPaymentDialog
          payment={cardPayment}
          request={request}
          onComplete={completeCardPayment}
          onClose={closeCardPayment}
        />
      )}

      <main className={`booking-window-body${checkoutStep !== 'SEAT' ? ' checkout-mode' : selectedArea ? ' seat-selection-mode' : ''}`}>
        <section className="booking-layout-panel">
          {checkoutStep === 'SEAT' && eventDetail && eventDetail.schedules.length > 1 && (
            <div className="booking-schedule-strip">
              <strong>다른 회차 선택</strong>
              <div>
                {eventDetail.schedules.map((schedule) => (
                  <button
                    className={selectedScheduleId === schedule.eventId ? 'selected' : ''}
                    disabled={schedule.status !== 'ON_SALE'}
                    key={schedule.eventId}
                    type="button"
                    onClick={() => changeSchedule(schedule)}
                  >
                    <span>{getScheduleDateLabel(schedule.eventDateTime)}</span>
                    <em>{getScheduleTimeLabel(schedule.eventDateTime)}</em>
                  </button>
                ))}
              </div>
            </div>
          )}

          {checkoutStep === 'SEAT' && (
            <div className="booking-panel-title">
              <h1>{selectedArea ? '좌석 선택' : '구역 선택'}</h1>
              <button className="booking-full-layout-button" type="button" disabled={isCheckoutPreparing} onClick={showFullLayout}>
                좌석도 전체보기
              </button>
              <p>
                {selectedArea
                  ? '다른 구역을 보려면 좌석도 전체보기를 눌러 주세요.'
                  : '원하는 구역을 선택하면 해당 구역의 좌석 배치도가 표시됩니다.'}
              </p>
            </div>
          )}

          {(isLoading || captchaChallenge) && <div className="booking-state-box">{captchaChallenge ? '보안문자를 확인하면 구역 정보가 표시됩니다.' : '구역 정보를 불러오는 중입니다.'}</div>}
          {!isLoading && bookingLoadError && (
            <div className="booking-state-box" role="status">
              <p>{bookingLoadError}</p>
              <button type="button" onClick={() => setBookingReloadCount((count) => count + 1)}>다시 불러오기</button>
            </div>
          )}

          {!isLoading && !captchaChallenge && (
            <>
              {!selectedArea && (
                layoutMarkup ? (
                  <div
                    className="booking-layout-map large"
                    onClick={clickLayout}
                    onKeyDown={pressLayoutKey}
                    dangerouslySetInnerHTML={{ __html: layoutMarkup }}
                  />
                ) : (
                  <BookingAreaButtonGrid
                    areas={areas}
                    selectedAreaId={selectedAreaId}
                    onSelectArea={selectArea}
                  />
                )
              )}

              {selectedArea && checkoutStep === 'SEAT' && (
                <div className="booking-seat-selection-grid">
                  <BookingSeatMap
                    key={selectedArea.areaId}
                    isSeatLoading={isSeatLoading}
                    seats={seats}
                    selectedArea={selectedArea}
                    selectedSeatIds={selectedSeatIds}
                    onToggleSeat={toggleSeat}
                  />
                </div>
              )}

              {checkoutStep === 'PRICE' && (
                <BookingCheckoutPanel
                  coupons={userCoupons}
                  couponMessage={couponMessage}
                  onSelectCoupon={selectCoupon}
                  selectedCouponId={selectedUserCouponId}
                  selectedSeats={selectedSeats}
                />
              )}

              {checkoutStep === 'PAYMENT' && (
                <fieldset className="booking-payment-fieldset" disabled={isPaymentSubmitting}>
                  <BookingPaymentPanel
                    bankCompany={bankCompany}
                    onChangeBankCompany={setBankCompany}
                    deliveryInfo={deliveryInfo}
                    deliveryMethod={deliveryMethod}
                    isDeliverySameAsOrderer={isDeliverySameAsOrderer}
                    isPaymentInfoLoading={isPaymentInfoLoading}
                    isTermsAgreed={isTermsAgreed}
                    ordererInfo={ordererInfo}
                    paymentMethod={paymentMethod}
                    onChangeDeliveryInfo={setDeliveryInfo}
                    onChangeDeliveryMethod={setDeliveryMethod}
                    onChangeDeliverySameAsOrderer={setIsDeliverySameAsOrderer}
                    onChangeOrdererInfo={setOrdererInfo}
                    onChangePaymentMethod={setPaymentMethod}
                    onChangeTermsAgreed={setIsTermsAgreed}
                  />
                </fieldset>
              )}
            </>
          )}
        </section>

        <aside className="booking-side-panel">
          {checkoutStep === 'SEAT' ? (
            <>
              <section className="booking-side-section booking-side-layout-section">
                <div className="booking-side-title">
                  <strong>구역 배치도</strong>
                  <button className="booking-full-layout-button" type="button" disabled={isCheckoutPreparing} onClick={showFullLayout}>
                    좌석도 전체보기
                  </button>
                </div>

                {layoutMarkup ? (
                  <div className="booking-layout-map side zoomable">
                    <div className="booking-layout-zoom-controls" onMouseDown={(event) => event.stopPropagation()}>
                      <button type="button" onClick={() => zoomSideLayout(sideLayoutScale + 0.2)}>
                        +
                      </button>
                      <button type="button" onClick={() => zoomSideLayout(sideLayoutScale - 0.2)}>
                        −
                      </button>
                    </div>
                    <div
                      className="booking-layout-pan-layer"
                      style={sideLayoutStyle}
                      onClick={clickLayout}
                      onKeyDown={pressLayoutKey}
                      onMouseDown={startSideLayoutDrag}
                      onMouseLeave={cancelSideLayoutDrag}
                      onMouseMove={dragSideLayout}
                      onMouseUp={stopSideLayoutDrag}
                      dangerouslySetInnerHTML={{ __html: layoutMarkup }}
                    />
                  </div>
                ) : (
                  <BookingAreaButtonGrid
                    areas={areas}
                    selectedAreaId={selectedAreaId}
                    onSelectArea={selectArea}
                  />
                )}
              </section>

              <section className="booking-side-section booking-side-price-section">
                <div className="booking-side-title">
                  <strong>좌석 등급/가격</strong>
                </div>

                <div className="booking-price-list">
                  {areaPrices.length > 0 ? (
                    areaPrices.map((area) => (
                      <div className="booking-price-item" key={area.grade}>
                        <span>{getSeatGradeLabel(area.grade)}</span>
                        <strong>{area.price.toLocaleString()}원</strong>
                      </div>
                    ))
                  ) : (
                    <p>가격 정보가 없습니다.</p>
                  )}
                </div>

                <div className="booking-legend">
                  <span><i className="available" />선택 가능</span>
                  <span><i className="selected" />선택 좌석</span>
                  <span><i className="disabled" />선택 불가</span>
                </div>
                <div className="booking-seat-confirm">
                  <div className="booking-seat-confirm-summary" aria-live="polite">
                    <span>선택 좌석 {selectedSeats.length}매</span>
                    <strong>{selectedSeatAmount.toLocaleString()}원</strong>
                  </div>
                  <button
                    className="booking-next-button"
                    type="button"
                    disabled={selectedSeatIds.length === 0 || isCheckoutPreparing}
                    onClick={prepareCheckout}
                  >
                    {isCheckoutPreparing ? '예매 준비 중' : '좌석 선택 완료'}
                  </button>
                </div>
              </section>
            </>
          ) : (
            <section className="booking-side-section booking-checkout-side-section">
              <BookingCheckoutSelectionInfo
                selectedSchedule={selectedSchedule}
                selectedSeats={selectedSeats}
              />
              <BookingCheckoutSummary
                couponDiscountAmount={couponDiscountAmount}
                deliveryFeeAmount={checkoutStep === 'PAYMENT' ? deliveryFeeAmount : 0}
                finalPaymentAmount={checkoutStep === 'PAYMENT' ? finalPaymentAmount : basePaymentAmount}
                reservationFeeAmount={checkoutStep === 'PAYMENT' ? reservationFeeAmount : 0}
                selectedSeatAmount={selectedSeatAmount}
                showFees={checkoutStep === 'PAYMENT'}
              />
              <div className="booking-checkout-actions">
                <button className="booking-prev-button" type="button" disabled={isPaymentSubmitting} onClick={backToSeatSelection}>
                  이전
                </button>
                <button
                  className="booking-next-button"
                  type="button"
                  disabled={isPaymentInfoLoading || isPaymentSubmitting}
                  onClick={goNextCheckoutStep}
                >
                  {checkoutStep === 'PRICE' ? '다음' : isPaymentSubmitting ? (paymentMethod === 'CREDIT_CARD' ? '카드 결제 준비 중' : '가상계좌 발급 중') : '결제하기'}
                </button>
              </div>
            </section>
          )}
        </aside>
      </main>
    </section>
  );
}

function BookingAccountNumber({ accountNumber }: { accountNumber?: string | null }) {
  const [copyMessage, setCopyMessage] = useState('');
  const [isCopying, setIsCopying] = useState(false);
  const copyToastTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => () => {
    if (copyToastTimer.current !== null) clearTimeout(copyToastTimer.current);
  }, []);

  function showCopyToast(message: string, duration: number) {
    if (copyToastTimer.current !== null) clearTimeout(copyToastTimer.current);
    setCopyMessage(message);
    copyToastTimer.current = setTimeout(() => {
      setCopyMessage('');
      copyToastTimer.current = null;
    }, duration);
  }

  async function copyAccountNumber() {
    if (!accountNumber) return;
    setIsCopying(true);
    if (copyToastTimer.current !== null) clearTimeout(copyToastTimer.current);
    setCopyMessage('');
    try {
      await navigator.clipboard.writeText(accountNumber);
      showCopyToast('복사 됐습니다.', 1000);
    } catch {
      showCopyToast('복사하지 못했습니다. 다시 시도해주세요.', 3000);
    } finally {
      setIsCopying(false);
    }
  }

  return (
    <div>
      <div className="booking-account-number">
        <span>{accountNumber}</span>
        <button
          className="booking-account-copy-button"
          type="button"
          aria-label="계좌번호 복사"
          disabled={!accountNumber || isCopying}
          onClick={copyAccountNumber}
        >
          {isCopying ? '복사 중' : '복사'}
        </button>
      </div>
      {copyMessage && <div className="booking-account-copy-toast" role="status">{copyMessage}</div>}
    </div>
  );
}

function BookingCheckoutPanel({
  coupons,
  couponMessage,
  onSelectCoupon,
  selectedCouponId,
  selectedSeats,
}: {
  coupons: UserCouponResponse[];
  couponMessage: string;
  onSelectCoupon: (userCouponId: number | null) => void;
  selectedCouponId: number | null;
  selectedSeats: SeatResponse[];
}) {
  return (
    <div className="booking-checkout-panel">
      <BookingCheckoutStepper currentStep="PRICE" />

      <div className="booking-checkout-header">
        <h1>가격 / 쿠폰 선택</h1>
      </div>

      <div className="booking-checkout-grid">
        <section className="booking-checkout-card">
          <h2>선택 좌석</h2>
          <div className="booking-selected-seat-list">
            {selectedSeats.map((seat) => (
              <div className="booking-selected-seat-item" key={seat.seatId}>
                <span>{seat.seatName || `${seat.zone} ${seat.seatRow}열 ${seat.seatCol}번`}</span>
                <em>{getSeatGradeLabel(seat.grade)}</em>
                <strong>{seat.price.toLocaleString()}원</strong>
              </div>
            ))}
          </div>
        </section>

        <section className="booking-checkout-card">
          <h2>쿠폰 선택</h2>
          <div className="booking-coupon-select-wrap">
            <select
              className="booking-coupon-select"
              value={selectedCouponId ?? ''}
              onChange={(event) => onSelectCoupon(event.target.value ? Number(event.target.value) : null)}
            >
              <option value="">쿠폰 사용 안함 - 할인 없이 결제합니다.</option>
              {coupons.map((userCoupon) => (
                <option value={userCoupon.userCouponId} key={userCoupon.userCouponId}>
                  {userCoupon.coupon.name} · {formatCouponBenefit(userCoupon.coupon)}
                </option>
              ))}
            </select>
          </div>

          {coupons.length === 0 && (
            <p className="booking-coupon-empty">사용 가능한 쿠폰이 없습니다.</p>
          )}

          {couponMessage && <p className="booking-coupon-message">{couponMessage}</p>}
        </section>
      </div>
    </div>
  );
}

function BookingPaymentPanel({
  bankCompany,
  onChangeBankCompany,
  deliveryInfo,
  deliveryMethod,
  isDeliverySameAsOrderer,
  isPaymentInfoLoading,
  isTermsAgreed,
  ordererInfo,
  paymentMethod,
  onChangeDeliveryInfo,
  onChangeDeliveryMethod,
  onChangeDeliverySameAsOrderer,
  onChangeOrdererInfo,
  onChangePaymentMethod,
  onChangeTermsAgreed,
}: {
  bankCompany: BankCompany | '';
  onChangeBankCompany: (bank: BankCompany | '') => void;
  deliveryInfo: BookingDeliveryInfo;
  deliveryMethod: BookingDeliveryMethod;
  isDeliverySameAsOrderer: boolean;
  isPaymentInfoLoading: boolean;
  isTermsAgreed: boolean;
  ordererInfo: BookingOrdererInfo;
  paymentMethod: BookingPaymentMethod;
  onChangeDeliveryInfo: (info: BookingDeliveryInfo) => void;
  onChangeDeliveryMethod: (method: BookingDeliveryMethod) => void;
  onChangeDeliverySameAsOrderer: (sameAsOrderer: boolean) => void;
  onChangeOrdererInfo: (info: BookingOrdererInfo) => void;
  onChangePaymentMethod: (method: BookingPaymentMethod) => void;
  onChangeTermsAgreed: (agreed: boolean) => void;
}) {
  function updateOrderer(field: keyof BookingOrdererInfo, value: string) {
    onChangeOrdererInfo({ ...ordererInfo, [field]: value });
  }

  function updateDelivery(field: keyof BookingDeliveryInfo, value: string) {
    onChangeDeliveryInfo({ ...deliveryInfo, [field]: value });
  }

  return (
    <div className="booking-payment-panel">
      <BookingCheckoutStepper currentStep="PAYMENT" />

      <div className="booking-checkout-header">
        <h1>수령 / 결제 정보 입력</h1>
      </div>

      {isPaymentInfoLoading && <div className="booking-state-box">결제 정보를 불러오는 중입니다.</div>}

      <section className="booking-payment-card">
        <div className="booking-payment-card-title">
          <h2>수령 방법</h2>
          <p>티켓 수령 방식과 주문자 정보를 확인해주세요.</p>
        </div>

        <div className="booking-delivery-methods">
          <label className={deliveryMethod === 'PICKUP' ? 'selected' : ''}>
            <input
              checked={deliveryMethod === 'PICKUP'}
              name="delivery-method"
              type="radio"
              onChange={() => onChangeDeliveryMethod('PICKUP')}
            />
            <span>
              <strong>현장 수령</strong>
              <em>공연 당일 현장에서 본인 확인 후 수령합니다.</em>
            </span>
          </label>
          <label className={deliveryMethod === 'DELIVERY' ? 'selected' : ''}>
            <input
              checked={deliveryMethod === 'DELIVERY'}
              name="delivery-method"
              type="radio"
              onChange={() => onChangeDeliveryMethod('DELIVERY')}
            />
            <span>
              <strong>배송</strong>
              <em>등록된 배송지로 티켓을 발송합니다.</em>
            </span>
          </label>
        </div>

        <div className="booking-form-section">
          <h3>주문자 정보</h3>
          <div className="booking-payment-form-grid">
            <label>
              <span>이름</span>
              <input value={ordererInfo.name} onChange={(event) => updateOrderer('name', event.target.value)} />
            </label>
            <label>
              <span>연락처</span>
              <input value={ordererInfo.phoneNumber} onChange={(event) => updateOrderer('phoneNumber', event.target.value)} />
            </label>
            <label className="wide">
              <span>이메일</span>
              <input value={ordererInfo.email} onChange={(event) => updateOrderer('email', event.target.value)} />
            </label>
          </div>
        </div>

        {deliveryMethod === 'DELIVERY' && (
          <div className="booking-form-section">
            <div className="booking-form-section-title">
              <h3>배송지 정보</h3>
              <label>
                <input
                  checked={isDeliverySameAsOrderer}
                  type="checkbox"
                  onChange={(event) => onChangeDeliverySameAsOrderer(event.target.checked)}
                />
                <span>주문자 정보와 동일</span>
              </label>
            </div>
            <div className="booking-payment-form-grid">
              <label>
                <span>받는 사람</span>
                <input
                  value={deliveryInfo.recipientName}
                  readOnly={isDeliverySameAsOrderer}
                  onChange={(event) => updateDelivery('recipientName', event.target.value)}
                />
              </label>
              <label>
                <span>연락처</span>
                <input
                  value={deliveryInfo.recipientPhone}
                  readOnly={isDeliverySameAsOrderer}
                  onChange={(event) => updateDelivery('recipientPhone', event.target.value)}
                />
              </label>
              <label>
                <span>우편번호</span>
                <input value={deliveryInfo.zipCode} onChange={(event) => updateDelivery('zipCode', event.target.value)} />
              </label>
              <label className="wide">
                <span>주소</span>
                <input value={deliveryInfo.address} onChange={(event) => updateDelivery('address', event.target.value)} />
              </label>
              <label className="wide">
                <span>상세주소</span>
                <input value={deliveryInfo.detailAddress} onChange={(event) => updateDelivery('detailAddress', event.target.value)} />
              </label>
              <label className="wide">
                <span>배송 메시지</span>
                <input value={deliveryInfo.deliveryMessage} onChange={(event) => updateDelivery('deliveryMessage', event.target.value)} />
              </label>
            </div>
          </div>
        )}
      </section>

      <section className="booking-payment-card">
        <div className="booking-payment-card-title">
          <h2>결제 수단</h2>
          <p>결제 방식을 선택해주세요.</p>
        </div>
        <div className={`booking-bank-transfer-row${paymentMethod === 'BANK_TRANSFER' ? '' : ' full-width'}`}>
          <div className="booking-payment-methods booking-payment-method-single">
            <label className={paymentMethod === 'BANK_TRANSFER' ? 'selected' : ''}>
              <input
                checked={paymentMethod === 'BANK_TRANSFER'}
                name="payment-method"
                type="radio"
                onChange={() => onChangePaymentMethod('BANK_TRANSFER')}
              />
              <span>무통장 입금</span>
            </label>
          </div>
          {paymentMethod === 'BANK_TRANSFER' && (
            <div className="booking-payment-form-grid booking-bank-selector">
              <label>
                <span>입금 은행</span>
                <select value={bankCompany} onChange={(event) => onChangeBankCompany(event.target.value as BankCompany | '')}>
                  <option value="">은행을 선택해주세요</option>
                  {BANK_COMPANIES.map((bank) => <option key={bank.code} value={bank.code}>{bank.name}</option>)}
                </select>
              </label>
            </div>
          )}
        </div>
        {paymentMethod === 'BANK_TRANSFER' && (
          <p className="booking-bank-guide">발급된 계좌와 입금 기한은 예매 완료 화면에서 확인할 수 있습니다.</p>
        )}
        <div className="booking-payment-methods booking-payment-method-single">
          <label className={paymentMethod === 'CREDIT_CARD' ? 'selected' : ''}>
            <input
              checked={paymentMethod === 'CREDIT_CARD'}
              name="payment-method"
              type="radio"
              onChange={() => onChangePaymentMethod('CREDIT_CARD')}
            />
            <span>신용카드</span>
          </label>
        </div>
      </section>

      <section className="booking-payment-card">
        <div className="booking-payment-card-title">
          <h2>예매자 동의</h2>
          <p>예매 전 안내사항을 확인하고 동의해주세요.</p>
        </div>
        <ul className="booking-agreement-list">
          <li>신규 취소는 공연별 취소 기한 내 매일 23:50:00까지 접수하며, 미완료 요청의 재시도에는 최초 접수 조건을 적용합니다.</li>
          <li>예매 당일(한국 시간) 환불 신청 시 취소한 좌석의 예매 수수료도 반환하며, 다음 날부터는 예매 수수료를 반환하지 않습니다.</li>
          <li>관람일 및 회차 변경은 불가하며, 변경을 원할 경우 취소 후 다시 예매해야 합니다.</li>
          <li>배송 선택 시 티켓 배송이 시작된 이후에는 배송지 변경이 제한될 수 있습니다.</li>
          <li>부정 예매 또는 비정상적인 접근이 확인되면 예매가 취소될 수 있습니다.</li>
          <li>개인정보는 예매 확인, 티켓 수령, 고객 응대 목적으로 이용됩니다.</li>
        </ul>
        <div className="booking-agreement-check">
          <input
            checked={isTermsAgreed}
            type="checkbox"
            onChange={(event) => onChangeTermsAgreed(event.target.checked)}
          />
          <span>위 내용을 모두 확인했으며 예매 진행에 동의합니다.</span>
        </div>
      </section>
    </div>
  );
}

function BookingCheckoutStepper({ currentStep }: { currentStep: 'SEAT' | 'PRICE' | 'PAYMENT' | 'COMPLETE' }) {
  const steps = [
    { key: 'SEAT', label: '좌석선택' },
    { key: 'PRICE', label: '가격/쿠폰선택' },
    { key: 'PAYMENT', label: '결제하기' },
    { key: 'COMPLETE', label: '예매완료' },
  ];
  const currentStepIndex = steps.findIndex((step) => step.key === currentStep);

  return (
    <nav className="booking-checkout-stepper" aria-label="예매 진행 단계">
      {steps.map((step, index) => {
        const isActive = step.key === currentStep;
        const isCompleted = index < currentStepIndex;

        return (
          <div
            className={`booking-checkout-step${isActive ? ' active' : ''}${isCompleted ? ' completed' : ''}`}
            key={step.key}
          >
            <span>{index + 1}</span>
            <strong>{step.label}</strong>
          </div>
        );
      })}
    </nav>
  );
}

function BookingCheckoutSelectionInfo({
  selectedSchedule,
  selectedSeats,
}: {
  selectedSchedule: EventSchedule | null;
  selectedSeats: SeatResponse[];
}) {
  return (
    <section className="booking-selection-summary">
      <div className="booking-selection-date">
        <span>공연일</span>
        <strong>{selectedSchedule ? getScheduleDateTimeLabel(selectedSchedule.eventDateTime) : '-'}</strong>
      </div>

      <div className="booking-selection-count">
        <span>선택 좌석</span>
        <strong>총 {selectedSeats.length}석 선택</strong>
      </div>

      <div className="booking-selection-seat-list">
        {selectedSeats.map((seat) => (
          <div className="booking-selection-seat" key={seat.seatId}>
            <span>{getSeatGradeLabel(seat.grade)}</span>
            <strong>{seat.seatName || `${seat.zone} ${seat.seatRow}열 ${seat.seatCol}번`}</strong>
          </div>
        ))}
      </div>
    </section>
  );
}

function BookingCheckoutSummary({
  couponDiscountAmount,
  deliveryFeeAmount,
  finalPaymentAmount,
  reservationFeeAmount,
  selectedSeatAmount,
  showFees,
}: {
  couponDiscountAmount: number;
  deliveryFeeAmount: number;
  finalPaymentAmount: number;
  reservationFeeAmount: number;
  selectedSeatAmount: number;
  showFees: boolean;
}) {
  return (
    <aside className="booking-payment-summary">
      <div>
        <span>티켓 금액</span>
        <strong>{selectedSeatAmount.toLocaleString()}원</strong>
      </div>
      <div>
        <span>쿠폰 할인</span>
        <strong>-{couponDiscountAmount.toLocaleString()}원</strong>
      </div>
      {showFees && (
        <>
          <div>
            <span>예매 수수료</span>
            <strong>{reservationFeeAmount.toLocaleString()}원</strong>
          </div>
          <div>
            <span>배송 수수료</span>
            <strong>{deliveryFeeAmount.toLocaleString()}원</strong>
          </div>
        </>
      )}
      <div className="total">
        <span>결제 예정 금액</span>
        <strong>{finalPaymentAmount.toLocaleString()}원</strong>
      </div>
    </aside>
  );
}

function BookingAreaButtonGrid({
  areas,
  selectedAreaId,
  onSelectArea,
}: {
  areas: AreaResponse[];
  selectedAreaId: number | null;
  onSelectArea: (area: AreaResponse) => void;
}) {
  return (
    <div className="booking-area-button-grid">
      {areas.map((area) => (
        <button
          className={selectedAreaId === area.areaId ? 'selected' : ''}
          key={area.areaId}
          type="button"
          onClick={() => onSelectArea(area)}
        >
          <strong>{area.areaName}</strong>
          <span>{getSeatGradeLabel(area.grade)}</span>
        </button>
      ))}
    </div>
  );
}

function BookingSeatMap({
  isSeatLoading,
  seats,
  selectedArea,
  selectedSeatIds,
  onToggleSeat,
}: {
  isSeatLoading: boolean;
  seats: SeatResponse[];
  selectedArea: AreaResponse;
  selectedSeatIds: number[];
  onToggleSeat: (seat: SeatResponse) => void;
}) {
  const [zoom, setZoom] = useState(100);
  const viewportRef = useRef<HTMLDivElement>(null);
  const zoomCenter = useRef<{ x: number; y: number } | null>(null);

  function changeZoom(nextZoom: number) {
    const viewport = viewportRef.current;
    if (!viewport) return;

    zoomCenter.current = {
      x: (viewport.scrollLeft + viewport.clientWidth / 2) / viewport.scrollWidth,
      y: (viewport.scrollTop + viewport.clientHeight / 2) / viewport.scrollHeight,
    };
    setZoom(nextZoom);
  }

  useLayoutEffect(() => {
    const viewport = viewportRef.current;
    const center = zoomCenter.current;
    if (!viewport || !center) return;

    viewport.scrollLeft = center.x * viewport.scrollWidth - viewport.clientWidth / 2;
    viewport.scrollTop = center.y * viewport.scrollHeight - viewport.clientHeight / 2;
    zoomCenter.current = null;
  }, [zoom]);

  return (
    <div className="booking-seat-panel expanded">
      <div className="booking-seat-panel-title">
        <strong>{selectedArea.areaName} 구역 좌석 배치도</strong>
        <span className="booking-seat-hint">좌석을 선택해 주세요.</span>
        {!isSeatLoading && seats.length > 0 && (
          <div className="booking-seat-zoom" role="group" aria-label="좌석 배치도 확대·축소">
            <button type="button" aria-label="좌석 배치도 축소" disabled={zoom === 100} onClick={() => changeZoom(zoom - 50)}>−</button>
            <span>{zoom}%</span>
            <button type="button" aria-label="좌석 배치도 확대" disabled={zoom === 400} onClick={() => changeZoom(zoom + 50)}>+</button>
          </div>
        )}
      </div>

      {isSeatLoading && <div className="booking-state-box compact">좌석을 불러오는 중입니다.</div>}
      {!isSeatLoading && seats.length === 0 && (
        <div className="booking-state-box compact">표시할 좌석 정보가 없습니다.</div>
      )}
      {!isSeatLoading && seats.length > 0 && (
        <div className="booking-seat-viewport" ref={viewportRef}>
          <div className="booking-seat-scale" style={{ '--seat-map-width': `${zoom}%` } as CSSProperties}>
            <BookingSeatSvg
              seats={seats}
              selectedSeatIds={selectedSeatIds}
              onToggleSeat={onToggleSeat}
            />
          </div>
        </div>
      )}
    </div>
  );
}

function BookingSeatSvg({
  seats,
  selectedSeatIds,
  onToggleSeat,
}: {
  seats: SeatResponse[];
  selectedSeatIds: number[];
  onToggleSeat: (seat: SeatResponse) => void;
}) {
  const seatYOffset = 10;
  const baseRenderedSeats = seats.map((seat) => {
    const seatWidth = seat.seatWidth ?? 14;
    const seatHeight = seat.seatHeight ?? 14;
    const seatX = seat.positionX ?? ((seat.seatCol || 1) - 1) * 18 + 80;
    const seatY = (seat.positionY ?? ((seat.seatRow || 1) - 1) * 18 + 80) + seatYOffset;

    return {
      seat,
      seatWidth,
      seatHeight,
      seatX,
      seatY,
    };
  });
  const baseMinSeatX = Math.min(...baseRenderedSeats.map(({ seatX }) => seatX));
  const baseMaxSeatX = Math.max(...baseRenderedSeats.map(({ seatX, seatWidth }) => seatX + seatWidth));
  const viewBoxX = 0;
  const viewBoxWidth = Math.max(760, baseMaxSeatX - baseMinSeatX + 120);
  const viewBoxCenterX = viewBoxX + viewBoxWidth / 2;
  const seatXOffset = viewBoxCenterX - (baseMinSeatX + baseMaxSeatX) / 2;
  const renderedSeats = baseRenderedSeats.map((renderedSeat) => ({
    ...renderedSeat,
    seatX: renderedSeat.seatX + seatXOffset,
  }));
  const minSeatX = Math.min(...renderedSeats.map(({ seatX }) => seatX));
  const maxSeatX = Math.max(...renderedSeats.map(({ seatX, seatWidth }) => seatX + seatWidth));
  const minSeatY = Math.min(...renderedSeats.map(({ seatY }) => seatY));
  const maxSeatY = Math.max(...renderedSeats.map(({ seatY, seatHeight }) => seatY + seatHeight));
  const stageWidth = Math.min(300, Math.max(180, maxSeatX - minSeatX));
  const stageHeight = 34;
  const stageGap = 88;
  const stageX = viewBoxCenterX - stageWidth / 2;
  const stageY = Math.max(8, minSeatY - stageHeight - stageGap);
  const viewBoxY = Math.min(0, stageY - 24);
  const viewBoxHeight = Math.max(520, maxSeatY - viewBoxY + 60);

  return (
    <svg
      className="booking-seat-map"
      viewBox={`${viewBoxX} ${viewBoxY} ${viewBoxWidth} ${viewBoxHeight}`}
      role="img"
      aria-label="좌석 배치도"
    >
      <rect className="booking-stage" x={stageX} y={stageY} width={stageWidth} height={stageHeight} rx="17" />
      <text className="booking-stage-text" x={stageX + stageWidth / 2} y={stageY + 22} textAnchor="middle">
        STAGE
      </text>
      {renderedSeats.map(({ seat, seatWidth, seatHeight, seatX, seatY }) => {
        const isSelected = selectedSeatIds.includes(seat.seatId);
        const seatStatusClass = isSeatAvailable(seat) ? 'available' : 'disabled';

        return (
          <rect
            className={`booking-seat ${seatStatusClass}${isSelected ? ' selected' : ''}`}
            key={getSeatKey(seat)}
            x={seatX}
            y={seatY}
            width={seatWidth}
            height={seatHeight}
            rx="3"
            transform={`rotate(${seat.rotation || 0} ${seatX + seatWidth / 2} ${seatY + seatHeight / 2})`}
            onClick={() => onToggleSeat(seat)}
          >
            <title>{seat.seatName}</title>
          </rect>
        );
      })}
    </svg>
  );
}

function buildBookingLayoutSvg(svgText: string, areas: AreaResponse[], selectedAreaId: number | null) {
  if (!svgText) {
    return '';
  }

  const parser = new DOMParser();
  const documentElement = parser.parseFromString(sanitizeLayoutSvg(svgText), 'image/svg+xml');
  const svgElement = documentElement.querySelector('svg');

  if (!svgElement) {
    return '';
  }

  const areaByKey = new Map<string, AreaResponse>();

  areas.forEach((area) => {
    areaByKey.set(normalizeLayoutKey(area.layoutKey), area);
    areaByKey.set(normalizeLayoutKey(area.areaName), area);
  });

  svgElement.classList.add('booking-area-svg');
  svgElement.setAttribute('preserveAspectRatio', 'xMidYMid meet');
  svgElement.querySelectorAll('path, rect, polygon').forEach((element) => {
    const areaKey = normalizeLayoutKey(getAreaKeyFromElement(element));
    const area = areaByKey.get(areaKey);

    if (!area) {
      return;
    }

    element.classList.add('booking-area-shape');
    element.setAttribute('data-area-id', String(area.areaId));
    element.setAttribute('tabindex', '0');
    element.setAttribute('role', 'button');
    element.setAttribute('aria-label', `${area.areaName} 구역 선택`);

    if (area.areaId === selectedAreaId) {
      element.classList.add('is-selected');
    }

    const titleElement = documentElement.createElementNS('http://www.w3.org/2000/svg', 'title');
    titleElement.textContent = `${area.areaName} · ${getSeatGradeLabel(area.grade)} · ${area.price.toLocaleString()}원`;
    element.appendChild(titleElement);
  });

  return sanitizeLayoutSvg(svgElement.outerHTML);
}

function ArrowIcon({ direction }: { direction: 'left' | 'right' }) {
  const points = direction === 'left' ? '38 10 14 32 38 54' : '26 10 50 32 26 54';

  return (
    <svg className="carousel-arrow-icon" viewBox="0 0 64 64" aria-hidden="true">
      <polyline points={points} />
    </svg>
  );
}

function LoginPage({
  onLoginSuccess,
  onNavigate,
  afterLogin,
}: {
  onLoginSuccess: (name: string) => void;
  afterLogin: Page;
  onNavigate: (page: Page) => void;
}) {
  const [loginForm, setLoginForm] = useState<LoginForm>(initialLoginForm);
  const [isLoginIdSaved, setIsLoginIdSaved] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);

  useEffect(() => {
    const savedLoginId = getCookie(savedLoginIdCookieName);

    if (savedLoginId) {
      setLoginForm((currentForm) => ({ ...currentForm, userId: savedLoginId }));
      setIsLoginIdSaved(true);
    }
  }, []);

  async function submitLogin(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setIsSubmitting(true);

    try {
      const tokens = await request<TokenResponse>('/auth/api/v1/login', {
        method: 'POST',
        body: JSON.stringify(loginForm),
      });

      if (!tokens.accessToken || !tokens.refreshToken) throw new Error('로그인 정보를 받지 못했습니다.');
      startLoginSession(window);
      sessionStorage.setItem('ticksy.accessToken', tokens.accessToken);
      sessionStorage.setItem('ticksy.refreshToken', tokens.refreshToken);

      // 로그인 응답에는 이름이 없으므로 사용자 서비스에서 직접 조회한다.
      let userName = loginForm.userId;
      try {
        const user = await request<UserInfoResponse>('/user/api/v1/select/me', { method: 'GET' });
        userName = user.name || userName;
      } catch (error) {
        if (error instanceof SessionExpiredError) throw error;
        // 사용자 정보 조회가 지연되어도 발급된 로그인 토큰은 유지한다.
      }
      sessionStorage.setItem('ticksy.userName', userName);

      if (isLoginIdSaved) {
        setCookie(savedLoginIdCookieName, loginForm.userId, 60 * 60 * 24 * 365);
      } else {
        deleteCookie(savedLoginIdCookieName);
      }

      onLoginSuccess(userName);
      onNavigate(afterLogin);
    } catch (error) {
      alert(error instanceof Error ? error.message : '로그인에 실패했습니다.');
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <section className="login-page">
      <button className="login-logo" type="button" onClick={() => onNavigate('home')}>
        Tickey
      </button>

      <div className="login-box">
        <form className="login-form" onSubmit={submitLogin}>
          <input
            autoComplete="username"
            placeholder="아이디 입력"
            required
            value={loginForm.userId}
            onChange={(event) => setLoginForm({ ...loginForm, userId: event.target.value })}
          />
          <input
            autoComplete="current-password"
            placeholder="비밀번호 입력"
            required
            type="password"
            value={loginForm.password}
            onChange={(event) => setLoginForm({ ...loginForm, password: event.target.value })}
          />

          <label className="login-remember">
            <input
              checked={isLoginIdSaved}
              type="checkbox"
              onChange={(event) => setIsLoginIdSaved(event.target.checked)}
            />
            <span>ID 저장</span>
          </label>

          <button className="login-submit-button" disabled={isSubmitting} type="submit">
          {isSubmitting ? '로그인 시도 중...' : '로그인'}
          </button>

        </form>

        <div className="login-links">
          <button type="button" onClick={() => onNavigate('findId')}>
            아이디 찾기
          </button>
          <span aria-hidden="true" />
          <button type="button" onClick={() => onNavigate('findPassword')}>
            비밀번호 찾기
          </button>
          <span aria-hidden="true" />
          <button type="button" onClick={() => onNavigate('signup')}>
            회원가입
          </button>
        </div>
      </div>

      <footer className="login-footer">
        <nav aria-label="로그인 페이지 정책">
          <button type="button">이용약관</button>
          <span aria-hidden="true" />
          <button type="button">위치기반서비스이용약관</button>
          <span aria-hidden="true" />
          <button type="button">개인정보처리방침</button>
        </nav>
        <p>문의전화 : 1588-4926 (평일 09:00-18:00, 유료)</p>
        <p>© Tickey Corp.</p>
      </footer>
    </section>
  );
}

function FindIdPage({ onNavigate }: { onNavigate: (page: Page) => void }) {
  const [findIdMethod, setFindIdMethod] = useState<FindIdMethod>('phone');
  const [findIdForm, setFindIdForm] = useState(initialFindIdForm);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [foundUserId, setFoundUserId] = useState('');

  async function submitFindId(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setIsSubmitting(true);

    try {
      const response = await request<FindUserIdResponse>(
        `/user/api/v1/find/id/${findIdMethod}`,
        {
          method: 'POST',
          body: JSON.stringify({
            name: findIdForm.name,
            phoneNumber: findIdMethod === 'phone' ? findIdForm.phoneNumber : undefined,
            email: findIdMethod === 'email' ? findIdForm.email : undefined,
          }),
        },
      );

      setFoundUserId(response.maskedUserId);
    } catch (error) {
      alert(error instanceof Error ? error.message : '입력한 정보가 가입 정보와 일치하지 않습니다.');
    } finally {
      setIsSubmitting(false);
    }
  }

  function changeFindIdMethod(method: FindIdMethod) {
    setFindIdMethod(method);
    setFindIdForm(initialFindIdForm);
    setFoundUserId('');
  }

  return (
    <section className="find-id-page">
      <button className="login-logo" type="button" onClick={() => onNavigate('home')}>
        Tickey
      </button>

      <div className="find-id-box">
        <div className="find-id-heading">
          <h1>아이디 찾기</h1>
          <p>가입 시 등록한 정보로 Tickey 아이디를 확인하세요.</p>
        </div>

        <div className="find-id-tabs" role="tablist" aria-label="아이디 찾기 방법">
          <button
            className={findIdMethod === 'phone' ? 'active' : ''}
            type="button"
            onClick={() => changeFindIdMethod('phone')}
          >
            휴대폰 번호로 인증
          </button>
          <button
            className={findIdMethod === 'email' ? 'active' : ''}
            type="button"
            onClick={() => changeFindIdMethod('email')}
          >
            이메일로 인증
          </button>
        </div>

        <form className="find-id-form" onSubmit={submitFindId}>
          <label className="signup-field">
            <span>
              <em>*</em>이름
            </span>
            <input
              autoComplete="name"
              placeholder="이름 입력"
              required
              value={findIdForm.name}
              onChange={(event) => setFindIdForm({ ...findIdForm, name: event.target.value })}
            />
          </label>

          {findIdMethod === 'phone' ? (
            <label className="signup-field">
              <span>
                <em>*</em>휴대폰 번호
              </span>
              <input
                autoComplete="tel"
                placeholder="010-0000-0000"
                required
                value={findIdForm.phoneNumber}
                onChange={(event) =>
                  setFindIdForm({ ...findIdForm, phoneNumber: event.target.value })
                }
              />
            </label>
          ) : (
            <label className="signup-field">
              <span>
                <em>*</em>이메일
              </span>
              <input
                autoComplete="email"
                placeholder="tickey@example.com"
                required
                type="email"
                value={findIdForm.email}
                onChange={(event) => setFindIdForm({ ...findIdForm, email: event.target.value })}
              />
            </label>
          )}

          <button className="find-id-submit-button" disabled={isSubmitting} type="submit">
            {isSubmitting ? '조회 중...' : '조회하기'}
          </button>
        </form>

        <div className="find-id-links">
          <button type="button" onClick={() => onNavigate('login')}>
            로그인
          </button>
          <span aria-hidden="true" />
          <button type="button" onClick={() => onNavigate('signup')}>
            회원가입
          </button>
        </div>
      </div>

      {foundUserId && (
        <div className="signup-alert-backdrop" role="alertdialog" aria-modal="true">
          <div className="signup-alert">
            <strong>아이디를 찾았습니다.</strong>
            <p>회원님의 아이디는 {foundUserId} 입니다.</p>
            <button type="button" onClick={() => onNavigate('login')}>
              로그인 화면으로 이동
            </button>
          </div>
        </div>
      )}
    </section>
  );
}

function FindPasswordPage({ onNavigate }: { onNavigate: (page: Page) => void }) {
  const [findPasswordMethod, setFindPasswordMethod] = useState<FindIdMethod>('phone');
  const [findPasswordForm, setFindPasswordForm] = useState(initialFindPasswordForm);
  const [resetToken, setResetToken] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isResetting, setIsResetting] = useState(false);
  const [isPasswordVisible, setIsPasswordVisible] = useState(false);
  const [isSuccessAlertOpen, setIsSuccessAlertOpen] = useState(false);

  async function submitFindPassword(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setIsSubmitting(true);

    try {
      const response = await request<FindPasswordResponse>(
        `/user/api/v1/find/password/${findPasswordMethod}`,
        {
          method: 'POST',
          body: JSON.stringify({
            userId: findPasswordForm.userId,
            name: findPasswordForm.name,
            phoneNumber:
              findPasswordMethod === 'phone' ? findPasswordForm.phoneNumber : undefined,
            email: findPasswordMethod === 'email' ? findPasswordForm.email : undefined,
          }),
        },
      );

      setResetToken(response.resetToken);
    } catch (error) {
      alert(error instanceof Error ? error.message : '입력한 정보가 가입 정보와 일치하지 않습니다.');
    } finally {
      setIsSubmitting(false);
    }
  }

  async function submitResetPassword(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    if (findPasswordForm.password !== findPasswordForm.passwordConfirm) {
      alert('비밀번호가 일치하지 않습니다.');
      return;
    }

    setIsResetting(true);

    try {
      await request('/user/api/v1/reset/password', {
        method: 'POST',
        body: JSON.stringify({
          resetToken,
          password: findPasswordForm.password,
        }),
      });

      setIsSuccessAlertOpen(true);
    } catch (error) {
      alert(error instanceof Error ? error.message : '비밀번호 변경에 실패했습니다.');
    } finally {
      setIsResetting(false);
    }
  }

  function changeFindPasswordMethod(method: FindIdMethod) {
    setFindPasswordMethod(method);
    setFindPasswordForm(initialFindPasswordForm);
    setResetToken('');
  }

  return (
    <section className="find-id-page">
      <button className="login-logo" type="button" onClick={() => onNavigate('home')}>
        Tickey
      </button>

      <div className="find-id-box">
        <div className="find-id-heading">
          <h1>비밀번호 찾기</h1>
          <p>
            {resetToken
              ? '새 비밀번호를 입력해 주세요.'
              : '가입 시 등록한 정보로 비밀번호를 재설정하세요.'}
          </p>
        </div>

        {!resetToken ? (
          <>
            <div className="find-id-tabs" role="tablist" aria-label="비밀번호 찾기 방법">
              <button
                className={findPasswordMethod === 'phone' ? 'active' : ''}
                type="button"
                onClick={() => changeFindPasswordMethod('phone')}
              >
                휴대폰 번호로 인증
              </button>
              <button
                className={findPasswordMethod === 'email' ? 'active' : ''}
                type="button"
                onClick={() => changeFindPasswordMethod('email')}
              >
                이메일로 인증
              </button>
            </div>

            <form className="find-id-form" onSubmit={submitFindPassword}>
              <label className="signup-field">
                <span>
                  <em>*</em>ID
                </span>
                <input
                  autoComplete="username"
                  placeholder="아이디 입력"
                  required
                  value={findPasswordForm.userId}
                  onChange={(event) =>
                    setFindPasswordForm({ ...findPasswordForm, userId: event.target.value })
                  }
                />
              </label>
              <label className="signup-field">
                <span>
                  <em>*</em>이름
                </span>
                <input
                  autoComplete="name"
                  placeholder="이름 입력"
                  required
                  value={findPasswordForm.name}
                  onChange={(event) =>
                    setFindPasswordForm({ ...findPasswordForm, name: event.target.value })
                  }
                />
              </label>

              {findPasswordMethod === 'phone' ? (
                <label className="signup-field">
                  <span>
                    <em>*</em>휴대폰 번호
                  </span>
                  <input
                    autoComplete="tel"
                    placeholder="010-0000-0000"
                    required
                    value={findPasswordForm.phoneNumber}
                    onChange={(event) =>
                      setFindPasswordForm({
                        ...findPasswordForm,
                        phoneNumber: event.target.value,
                      })
                    }
                  />
                </label>
              ) : (
                <label className="signup-field">
                  <span>
                    <em>*</em>이메일
                  </span>
                  <input
                    autoComplete="email"
                    placeholder="tickey@example.com"
                    required
                    type="email"
                    value={findPasswordForm.email}
                    onChange={(event) =>
                      setFindPasswordForm({ ...findPasswordForm, email: event.target.value })
                    }
                  />
                </label>
              )}

              <button className="find-id-submit-button" disabled={isSubmitting} type="submit">
                {isSubmitting ? '확인 중...' : '확인하기'}
              </button>
            </form>
          </>
        ) : (
          <form className="find-id-form" onSubmit={submitResetPassword}>
            <label className="signup-field">
              <span>
                <em>*</em>새 비밀번호
              </span>
              <div className="signup-password-input">
                <input
                  autoComplete="new-password"
                  minLength={8}
                  placeholder="새 비밀번호 입력"
                  required
                  type={isPasswordVisible ? 'text' : 'password'}
                  value={findPasswordForm.password}
                  onChange={(event) =>
                    setFindPasswordForm({ ...findPasswordForm, password: event.target.value })
                  }
                />
                <button
                  className={isPasswordVisible ? 'visible' : ''}
                  type="button"
                  onClick={() => setIsPasswordVisible((isVisible) => !isVisible)}
                  aria-label={isPasswordVisible ? '비밀번호 숨기기' : '비밀번호 보기'}
                >
                  <span className="tossface-icon" aria-hidden="true">{isPasswordVisible ? '👁' : '🔒'}</span>
                </button>
              </div>
            </label>
            <label className="signup-field">
              <span>
                <em>*</em>새 비밀번호 확인
              </span>
              <input
                autoComplete="new-password"
                minLength={8}
                placeholder="새 비밀번호 재입력"
                required
                type={isPasswordVisible ? 'text' : 'password'}
                value={findPasswordForm.passwordConfirm}
                onChange={(event) =>
                  setFindPasswordForm({
                    ...findPasswordForm,
                    passwordConfirm: event.target.value,
                  })
                }
              />
            </label>

            <button className="find-id-submit-button" disabled={isResetting} type="submit">
              {isResetting ? '변경 중...' : '비밀번호 변경'}
            </button>
          </form>
        )}

        <div className="find-id-links">
          <button type="button" onClick={() => onNavigate('login')}>
            로그인
          </button>
          <span aria-hidden="true" />
          <button type="button" onClick={() => onNavigate('findId')}>
            아이디 찾기
          </button>
        </div>
      </div>
      {isSuccessAlertOpen && (
        <div className="signup-alert-backdrop" role="alertdialog" aria-modal="true">
          <div className="signup-alert">
            <strong>비밀번호가 변경되었습니다.</strong>
            <p>새 비밀번호로 로그인해 주세요.</p>
            <button type="button" onClick={() => onNavigate('login')}>
              로그인 화면으로 이동
            </button>
          </div>
        </div>
      )}
    </section>
  );
}

function SignupPage({ onNavigate }: { onNavigate: (page: Page) => void }) {
  const [signupForm, setSignupForm] = useState<SignupForm>(initialSignupForm);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isCheckingUserId, setIsCheckingUserId] = useState(false);
  const [isUserIdChecked, setIsUserIdChecked] = useState(false);
  const [userIdCheckMessage, setUserIdCheckMessage] = useState('');
  const [isSignupPasswordVisible, setIsSignupPasswordVisible] = useState(false);
  const [isSignupSuccessAlertOpen, setIsSignupSuccessAlertOpen] = useState(false);
  const [isBirthDateCalendarOpen, setIsBirthDateCalendarOpen] = useState(false);
  const [birthDateCalendarMonth, setBirthDateCalendarMonth] = useState(() =>
    getCalendarMonthFromValue(initialSignupForm.birthDate),
  );
  const birthDateCalendarRef = useRef<HTMLDivElement>(null);
  const birthDateCalendarDays = getCalendarDays(birthDateCalendarMonth);
  const birthDateMonthLabel = `${birthDateCalendarMonth.getFullYear()}.${String(
    birthDateCalendarMonth.getMonth() + 1,
  ).padStart(2, '0')}`;

  useEffect(() => {
    function closeCalendarOnOutsideClick(event: MouseEvent) {
      if (
        birthDateCalendarRef.current &&
        !birthDateCalendarRef.current.contains(event.target as Node)
      ) {
        setIsBirthDateCalendarOpen(false);
      }
    }

    document.addEventListener('mousedown', closeCalendarOnOutsideClick);

    return () => document.removeEventListener('mousedown', closeCalendarOnOutsideClick);
  }, []);

  function updateSignupForm(nextForm: SignupForm) {
    if (nextForm.userId !== signupForm.userId) {
      setIsUserIdChecked(false);
      setUserIdCheckMessage('');
    }

    setSignupForm(nextForm);
  }

  async function checkUserIdDuplication() {
    if (!signupForm.userId.trim()) {
      alert('아이디를 먼저 입력해 주세요.');
      return;
    }

    setIsCheckingUserId(true);
    setUserIdCheckMessage('');

    try {
      await request(`/user/api/v1/check/duplication/${encodeURIComponent(signupForm.userId)}`, {
        method: 'GET',
      });

      setIsUserIdChecked(true);
      setUserIdCheckMessage('사용 가능한 아이디입니다.');
    } catch (error) {
      setIsUserIdChecked(false);
      setUserIdCheckMessage('');
      alert(error instanceof Error ? error.message : '이미 사용 중인 아이디입니다.');
    } finally {
      setIsCheckingUserId(false);
    }
  }

  function openBirthDatePicker() {
    setBirthDateCalendarMonth(getCalendarMonthFromValue(signupForm.birthDate));
    setIsBirthDateCalendarOpen((isOpen) => !isOpen);
  }

  function moveBirthDateCalendarMonth(monthOffset: number) {
    setBirthDateCalendarMonth(
      (monthDate) => new Date(monthDate.getFullYear(), monthDate.getMonth() + monthOffset, 1),
    );
  }

  function selectBirthDate(date: Date) {
    setSignupForm({ ...signupForm, birthDate: formatDateInput(date) });
    setIsBirthDateCalendarOpen(false);
  }

  async function submitSignup(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    if (!isUserIdChecked) {
      alert('아이디 중복체크를 진행해 주세요.');
      return;
    }

    if (signupForm.password !== signupForm.passwordConfirm) {
      alert('비밀번호가 일치하지 않습니다.');
      return;
    }

    setIsSubmitting(true);

    try {
      const { passwordConfirm, ...requestBody } = signupForm;

      await request('/user/api/v1/signup', {
        method: 'POST',
        body: JSON.stringify({
          ...requestBody,
          birthDate: requestBody.birthDate || null,
        }),
      });

      setSignupForm(initialSignupForm);
      setIsUserIdChecked(false);
      setUserIdCheckMessage('');
      setIsSignupPasswordVisible(false);
      setIsSignupSuccessAlertOpen(true);
    } catch (error) {
      alert(error instanceof Error ? error.message : '회원가입에 실패했습니다.');
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <section className="signup-page">
      <button className="login-logo" type="button" onClick={() => onNavigate('home')}>
        Tickey
      </button>

      <div className="signup-box">
        <div className="signup-heading">
          <h1>회원가입</h1>
          <p>Tickey 예매 서비스를 위한 기본 정보를 입력해 주세요.</p>
        </div>

        <form className="signup-form" onSubmit={submitSignup}>
          <label className="signup-field">
            <span>
              <em>*</em>ID
            </span>
            <div className="signup-id-row">
              <input
                autoComplete="username"
                placeholder="아이디 입력"
                required
                value={signupForm.userId}
                onChange={(event) =>
                  updateSignupForm({ ...signupForm, userId: event.target.value })
                }
              />
              <button disabled={isCheckingUserId} type="button" onClick={checkUserIdDuplication}>
                {isCheckingUserId ? '확인 중' : '중복체크'}
              </button>
            </div>
          </label>
          {userIdCheckMessage && (
            <p className={isUserIdChecked ? 'signup-check-message success' : 'signup-check-message'}>
              {userIdCheckMessage}
            </p>
          )}

          <label className="signup-field">
            <span>
              <em>*</em>Password
            </span>
            <div className="signup-password-input">
              <input
                autoComplete="new-password"
                minLength={8}
                placeholder="비밀번호 입력"
                required
                type={isSignupPasswordVisible ? 'text' : 'password'}
                value={signupForm.password}
                onChange={(event) =>
                  setSignupForm({ ...signupForm, password: event.target.value })
                }
              />
              <button
                className={isSignupPasswordVisible ? 'visible' : ''}
                type="button"
                onClick={() => setIsSignupPasswordVisible((isVisible) => !isVisible)}
                aria-label={isSignupPasswordVisible ? '비밀번호 숨기기' : '비밀번호 보기'}
              >
                <span className="tossface-icon" aria-hidden="true">{isSignupPasswordVisible ? '👁' : '🔒'}</span>
              </button>
            </div>
          </label>
          <label className="signup-field">
            <span>
              <em>*</em>Password 확인
            </span>
            <input
              className="signup-password-confirm-input"
              autoComplete="new-password"
              minLength={8}
              placeholder="비밀번호 재입력"
              required
              type={isSignupPasswordVisible ? 'text' : 'password'}
              value={signupForm.passwordConfirm}
              onChange={(event) =>
                setSignupForm({ ...signupForm, passwordConfirm: event.target.value })
              }
            />
          </label>

          <label className="signup-field">
            <span>
              <em>*</em>이름
            </span>
            <input
              autoComplete="name"
              placeholder="이름 입력"
              required
              value={signupForm.name}
              onChange={(event) => setSignupForm({ ...signupForm, name: event.target.value })}
            />
          </label>
          <label className="signup-field">
            <span>
              <em>*</em>핸드폰 번호
            </span>
            <input
              autoComplete="tel"
              placeholder="010-0000-0000"
              required
              value={signupForm.phoneNumber}
              onChange={(event) =>
                setSignupForm({ ...signupForm, phoneNumber: event.target.value })
              }
            />
          </label>
          <label className="signup-field">
            <span>
              <em>*</em>이메일
            </span>
            <input
              autoComplete="email"
              placeholder="tickey@example.com"
              required
              type="email"
              value={signupForm.email}
              onChange={(event) => setSignupForm({ ...signupForm, email: event.target.value })}
            />
          </label>
          <label className="signup-field">
            <span>생년월일</span>
            <div className="signup-date-input" ref={birthDateCalendarRef}>
              <input
                inputMode="numeric"
                pattern="\d{4}-\d{2}-\d{2}"
                placeholder="YYYY-MM-DD"
                value={signupForm.birthDate}
                onChange={(event) =>
                  setSignupForm({ ...signupForm, birthDate: event.target.value })
                }
              />
              <button type="button" onClick={openBirthDatePicker} aria-label="생년월일 선택" />
              {isBirthDateCalendarOpen && (
                <div className="signup-calendar" role="dialog" aria-label="생년월일 달력">
                  <div className="signup-calendar-header">
                    <button
                      type="button"
                      onClick={() => moveBirthDateCalendarMonth(-1)}
                      aria-label="이전 달"
                    >
                      ‹
                    </button>
                    <strong>{birthDateMonthLabel}</strong>
                    <button
                      type="button"
                      onClick={() => moveBirthDateCalendarMonth(1)}
                      aria-label="다음 달"
                    >
                      ›
                    </button>
                  </div>
                  <div className="signup-calendar-weekdays">
                    {calendarWeekdays.map((weekday) => (
                      <span key={weekday}>{weekday}</span>
                    ))}
                  </div>
                  <div className="signup-calendar-days">
                    {birthDateCalendarDays.map(({ date, dateText, isCurrentMonth }) => (
                      <button
                        className={[
                          isCurrentMonth ? '' : 'muted',
                          signupForm.birthDate === dateText ? 'selected' : '',
                        ]
                          .filter(Boolean)
                          .join(' ')}
                        type="button"
                        key={dateText}
                        onClick={() => selectBirthDate(date)}
                      >
                        {date.getDate()}
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </div>
          </label>

          <button className="signup-submit-button" disabled={isSubmitting} type="submit">
            {isSubmitting ? '처리 중...' : '가입하기'}
          </button>
        </form>

        <div className="signup-links">
          <span>이미 계정이 있나요?</span>
          <button type="button" onClick={() => onNavigate('login')}>
            로그인
          </button>
        </div>
      </div>

      {isSignupSuccessAlertOpen && (
        <div className="signup-alert-backdrop" role="alertdialog" aria-modal="true">
          <div className="signup-alert">
            <strong>회원가입이 완료되었습니다.</strong>
            <p>로그인 화면으로 이동해서 Tickey 서비스를 이용해 주세요.</p>
            <button type="button" onClick={() => onNavigate('login')}>
              로그인 화면으로 이동
            </button>
          </div>
        </div>
      )}
    </section>
  );
}

function SiteFooter({
  onNavigateToCustomerService,
}: {
  onNavigateToCustomerService: (tab: CustomerServiceTab, guideTab?: GuideTab) => void;
}) {
  return (
    <footer className="site-footer">
      <div className="footer-inner">
        <nav className="footer-links" aria-label="서비스 정책">
          <button type="button">회사소개</button>
          <button type="button">이용약관</button>
          <button type="button">개인정보처리방침</button>
          <button type="button">청소년보호정책</button>
          <button type="button">티켓판매안내</button>
          <button type="button" onClick={() => onNavigateToCustomerService('notice')}>고객센터</button>
        </nav>

        <div className="footer-content">
          <div className="footer-company">
            <strong>Tickey</strong>
            <p>
              주식회사 티키 · 대표이사 백범 · 사업자등록번호 214-88-73021 ·
              통신판매업신고 2026-서울강남-04812
            </p>
            <p>
              서울특별시 강남구 테헤란로 427, 12층 · 개인정보보호책임자 이서연 ·
              이메일 help@tickey.example
            </p>
            <p>
              Tickey는 통신판매중개자로서 공연 주최사가 등록한 상품 정보 및 거래에 대한
              책임은 각 판매자에게 있습니다.
            </p>
          </div>

          <div className="footer-contact">
            <span>고객센터</span>
            <strong>1588-4926</strong>
            <p>평일 09:00 - 18:00</p>
            <p>점심 12:30 - 13:30 · 주말/공휴일 휴무</p>
          </div>
        </div>

        <p className="footer-copy">
          © Tickey Corp. All rights reserved. · <a className="font-credit" href="https://toss.im/tossface/copyright" target="_blank" rel="noreferrer">아이콘 제공 · 토스팀 토스페이스</a>
        </p>
      </div>
    </footer>
  );
}

function TopButton() {
  const [isVisible, setIsVisible] = useState(() => window.scrollY >= 280);

  useEffect(() => {
    const updateVisibility = () => setIsVisible(window.scrollY >= 280);
    window.addEventListener('scroll', updateVisibility, { passive: true });
    return () => window.removeEventListener('scroll', updateVisibility);
  }, []);

  function scrollToTop() {
    window.scrollTo({ top: 0, behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth' });
  }

  if (!isVisible) return null;

  return (
    <button className="top-button" type="button" onClick={scrollToTop} aria-label="맨 위로 이동">
      <span className="top-button-chevron" aria-hidden="true" />
      <span>TOP</span>
    </button>
  );
}

const authentication = createWindowAuthentication(window, () => getPageFromLocation() === 'bookingWindow');
const request = createAuthenticatedRequest({
  storage: authentication.storage,
  refreshState: authentication.refreshState,
  fetch: window.fetch.bind(window),
  onSessionExpired: (message) => window.dispatchEvent(new CustomEvent(SESSION_EXPIRED_EVENT, { detail: message })),
});

function clearLoginStorage() {
  clearAuthenticationStorage(sessionStorage);
  clearQueueTokenStorage();
}

function clearQueueTokenStorage() {
  Object.keys(sessionStorage)
    .filter((key) =>
      key.startsWith('ticksy.waitingToken.')
      || key.startsWith('ticksy.activeToken.')
      || key.startsWith('ticksy.activeTokenExpiresAt.'))
    .forEach((key) => sessionStorage.removeItem(key));
}

export default App;

