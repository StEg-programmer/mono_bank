import {auth, request, encode, ApiError} from './api.js';
const storageKey = 'minibank.operations.v1';
let busy = false;
export function records() {
  let all;
  try {all = JSON.parse(localStorage.getItem(storageKey) || '[]');} catch {throw new Error('Журнал операций повреждён. Не отправляйте новую операцию до сверки с банком.');}
  if (!Array.isArray(all)) throw new Error('Некорректный журнал операций');
  return all;
}
export const mine = () => records().filter(r => r.userId === auth.get()?.userId);
function save(record) {
  const all = records();
  const index = all.findIndex(r => r.id === record.id);
  if (index === -1) all.push(record); else all[index] = record;
  // A failed storage write stops the request before any money is sent.
  localStorage.setItem(storageKey, JSON.stringify(all));
  window.dispatchEvent(new Event('operations-changed'));
}
const uncertainCodes = new Set(['OPERATION_RESULT_UNKNOWN','OPERATION_IN_PROGRESS','ALREADY_PROCESSING','REPAYMENT_IN_PROGRESS']);
export function unresolved() {return mine().some(r => r.state === 'unknown' || r.state === 'sending');}
export async function money({label, url, body, keyRequired=true, summary, note}, previous) {
  const run = async () => {
    if (busy) throw new Error('Дождитесь ответа текущей операции.');
    if (!auth.get()) throw new Error('Войдите в кабинет.');
    if (previous && previous.userId !== auth.get().userId) throw new Error('Операция принадлежит другому пользователю.');
    if (!previous && unresolved()) throw new Error('Сначала повторите запрос с неизвестным результатом в разделе «Денежные запросы».');
    const record = previous ? {...previous} : {id:crypto.randomUUID(), userId:auth.get().userId, label, url, summary, note, body:body === undefined ? undefined : encode(body), key:keyRequired ? crypto.randomUUID() : undefined, createdAt:new Date().toISOString()};
    busy = true;
    try {
      record.state = 'sending'; record.message = 'Ожидание подтверждения'; save(record);
      const result = await request(record.url, {method:'POST', rawBody:record.body, key:record.key});
      const statusOperation=/\/(payments|repayments)$/.test(record.url);
      const approval=/\/approve$/.test(record.url);
      const acknowledged=result && typeof result==='object' && result.id && (
        statusOperation ? result.status==='REJECTED' || (result.status==='COMPLETED' && result.transactionId) :
        approval ? ['ACTIVE','REPAID'].includes(result.status) && result.disbursementTransactionId :
        result.operationId && result.currency && result.amount != null
      );
      if (!acknowledged) {
        throw new ApiError('Сервер ещё не подтвердил завершение операции.',503,'OPERATION_RESULT_UNKNOWN');
      }
      record.state = result.status === 'REJECTED' ? 'rejected' : 'confirmed';
      record.message = record.state === 'confirmed' ? 'Сервер подтвердил операцию' : 'Операция отклонена';
      record.result = result; save(record);
      return {record, result};
    } catch (error) {
      record.state = !error.status || error.status >= 500 || error.status === 401 || uncertainCodes.has(error.code) ? 'unknown' : 'rejected';
      record.message = error.message; save(record); throw error;
    } finally {busy = false;}
  };
  if (navigator.locks) return navigator.locks.request('minibank-money', {ifAvailable:true}, lock => {
    if (!lock) throw new Error('Денежная операция уже выполняется в другой вкладке.');
    return run();
  });
  throw new Error('Браузер не поддерживает безопасную блокировку операций. Используйте современный браузер и localhost/HTTPS.');
}
