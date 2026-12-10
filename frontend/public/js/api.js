import {business} from './messages.js';
export class ApiError extends Error {
  constructor(message, status = 0, code = '') {super(message); this.status = status; this.code = code;}
}
export class Decimal {
  constructor(value) {
    if (!/^-?\d+(\.\d+)?$/.test(value)) throw new Error('Некорректное число');
    this.value = value.replace(/^(-?)0+(?=\d)/,'$1');
  }
}
// Preserve decimal input exactly, including amounts above Number.MAX_SAFE_INTEGER.
export function encode(value) {
  if (value instanceof Decimal) return value.value;
  if (Array.isArray(value)) return '[' + value.map(encode).join(',') + ']';
  if (value && typeof value === 'object') return '{' + Object.entries(value).map(([k,v]) => JSON.stringify(k) + ':' + encode(v)).join(',') + '}';
  return JSON.stringify(value);
}
let session;
try {session = JSON.parse(sessionStorage.getItem('minibank.session') || 'null');} catch {session = null;}
export const auth = {
  get: () => session,
  set(value) {session = value; sessionStorage.setItem('minibank.session', JSON.stringify(value));},
  clear() {session = null; sessionStorage.removeItem('minibank.session');},
};
export async function request(url, {method='GET', body, rawBody, key, binary=false, anonymous=false} = {}) {
  if (!url.startsWith('/api/')) throw new Error('Допустим только публичный API Gateway');
  const headers = {Accept: binary ? 'application/pdf' : 'application/json'};
  const token=!anonymous ? auth.get()?.token : undefined;
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined || rawBody !== undefined) headers['Content-Type'] = 'application/json';
  if (key) headers['Idempotency-Key'] = key;
  const abort = new AbortController();
  const timeout = setTimeout(() => abort.abort(), 30000);
  try {
    const response = await fetch(url, {method, headers, body:rawBody ?? (body === undefined ? undefined : encode(body)), signal:abort.signal, credentials:'omit', redirect:'error'});
    if (!response.ok) {
      let error = {};
      try {error = await response.json();} catch {}
      if (response.status === 401 && !anonymous && auth.get()?.token === token) {
        auth.clear(); window.dispatchEvent(new Event('session-expired'));
      }
      const fallback = {400:'Проверьте поля формы.',401:'Сессия истекла. Войдите снова.',403:'Недостаточно прав.',404:'Запись не найдена или недоступна.',409:'Операция конфликтует с текущим состоянием.',422:'Операция отклонена правилами банка.',503:'Сервис временно недоступен.'};
      throw new ApiError(business[error.code] || error.message || fallback[response.status] || `Ошибка сервера (${response.status})`, response.status, error.code);
    }
    if (binary) {
      if (!response.headers.get('Content-Type')?.includes('application/pdf')) throw new ApiError('Сервер не вернул PDF');
      const blob = await response.blob();
      if (!(await blob.slice(0,5).text()).startsWith('%PDF-')) throw new ApiError('Получен некорректный PDF');
      return blob;
    }
    return response.status === 204 ? null : await response.json();
  } catch (error) {
    if (error instanceof ApiError) throw error;
    throw new ApiError(error.name === 'AbortError' ? 'Время ожидания истекло.' : 'Нет подтверждённого ответа сервера. Проверьте соединение.');
  } finally {clearTimeout(timeout);}
}
export const query = values => {
  const params = new URLSearchParams(Object.entries(values).filter(([,v]) => v !== '' && v != null));
  return params.size ? '?' + params : '';
};
