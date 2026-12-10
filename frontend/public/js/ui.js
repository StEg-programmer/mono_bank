import {Decimal} from './api.js';
import {business} from './messages.js';
export const $ = (s, root=document) => root.querySelector(s);
export function node(tag, className='', text) {
  const el = document.createElement(tag); el.className = className;
  if (text !== undefined) el.textContent = text;
  return el;
}
export function button(text, action, secondary=true) {
  const el = node('button', secondary ? 'secondary' : '', text); el.type = 'button';
  el.addEventListener('click', async () => {
    if (el.disabled) return;
    el.disabled = true;
    try {await action();} catch (error) {toast(error.message, true);} finally {el.disabled = false;}
  }); return el;
}
export function toast(message, error=false) {
  const el = $('#toast'); el.textContent = message; el.className = error ? 'visible error' : 'visible';
  clearTimeout(toast.timer); toast.timer = setTimeout(() => el.className = '', 8000);
}
export function message(text, kind='note') {return node('p', kind, text);}
const words = {
  ACTIVE:'Активен', BLOCKED:'Заблокирован', VERIFIED:'Подтверждён', UNVERIFIED:'Не подтверждён', PENDING:'Ожидает',
  COMPLETED:'Завершено', PROCESSING:'В обработке', REJECTED:'Отклонено', UNDER_REVIEW:'На рассмотрении',
  DISBURSING:'Выдача выполняется', APPROVED:'Одобрено', DISBURSEMENT_FAILED:'Ошибка выдачи', REPAID:'Погашен',
  EMPLOYED:'Работа по найму', SELF_EMPLOYED:'Самозанятость', STUDENT:'Студент', UNEMPLOYED:'Без работы', RETIRED:'Пенсионер',
  STATEMENT:'Выписка', CREDIT_AGREEMENT:'Кредитный договор', SENT:'Отправлено', FAILED:'Не доставлено',
  DEPOSIT:'Пополнение', TRANSFER:'Перевод', EXCHANGE:'Обмен валют', CARD_PAYMENT:'Оплата картой',
  LOAN_DISBURSEMENT:'Выдача кредита', LOAN_REPAYMENT:'Погашение кредита', CUSTOMER:'Клиент', EMPLOYEE:'Сотрудник',
  sending:'Ожидание ответа', unknown:'Результат неизвестен', confirmed:'Подтверждено', rejected:'Отклонено',
};
export const label = value => words[value] || business[value] || value;
export const labels = {
  id:'ID',userId:'ID пользователя',customerId:'ID клиента',firstName:'Имя',lastName:'Фамилия',email:'Электронная почта',phone:'Телефон',birthDate:'Дата рождения',
  monthlyIncome:'Ежемесячный доход',employmentStatus:'Занятость',status:'Статус',verificationStatus:'Верификация',createdAt:'Создано',
  accountId:'ID счёта',accountNumber:'Номер счёта',currency:'Валюта',balance:'Баланс',type:'Тип',amount:'Сумма',description:'Назначение',
  sourceAccountId:'Счёт списания',targetAccountId:'Счёт получателя',targetAmount:'Сумма зачисления',targetCurrency:'Валюта зачисления',exchangeRate:'Курс',
  operationId:'ID операции',transactionId:'ID транзакции',cardId:'ID карты',cardNumber:'Номер карты',last4:'Последние цифры',holderName:'Держатель',expiresOn:'Действует до',merchant:'Продавец',
  code:'Код',name:'Название',annualRate:'Ставка, % годовых',minAmount:'Минимальная сумма',maxAmount:'Максимальная сумма',minTerm:'Срок от, мес.',maxTerm:'Срок до, мес.',active:'Активен',
  productId:'ID продукта',productName:'Продукт',termMonths:'Срок, мес.',rejectionReason:'Причина отказа',errorMessage:'Сообщение',errorStatus:'Код ошибки',rejectReason:'Причина отказа',
  loanId:'ID кредита',applicationId:'ID заявки',principal:'Сумма кредита',monthlyPayment:'Ежемесячный платёж',remainingDebt:'Остаток с процентами',startedAt:'Дата выдачи',
  number:'№ платежа',dueDate:'Дата платежа',principalPart:'Основной долг',interestPart:'Проценты',total:'Всего',paid:'Оплачен',scheduleId:'ID платежа графика',
  sourceId:'ID источника',periodFrom:'Период с',periodTo:'Период по',title:'Тема',text:'Текст',read:'Прочитано',emailStatus:'Доставка email',
  singleLimit:'На одну операцию',dailyLimit:'В сутки',minAge:'Возраст от',maxAge:'Возраст до',minIncome:'Минимальный доход',incomeMultiplier:'Множитель дохода',maxPaymentShare:'Максимальная доля платежа',
  allowed:'Разрешено',reasons:'Причины',age:'Возраст',timestamp:'Время',serviceName:'Сервис',action:'Действие',resourceId:'ID ресурса',details:'Подробности',
  disbursementOperationId:'ID операции выдачи',disbursementTransactionId:'ID транзакции выдачи',role:'Роль',client:'Клиент',
};
export function valueText(value, key='') {
  if (value === null || value === undefined || value === '') return '—';
  if (typeof value === 'boolean') return value ? 'Да' : 'Нет';
  if (Array.isArray(value)) return value.length ? value.map(v => valueText(v)).join(', ') : 'Нет';
  if (typeof value === 'object') return Object.entries(value).map(([k,v]) => `${labels[k] || k}: ${valueText(v,k)}`).join('; ');
  if(typeof value==='number' && ['amount','balance','principal','remainingDebt','monthlyPayment','monthlyIncome','maxAmount','minAmount','minIncome','singleLimit','dailyLimit','targetAmount','principalPart','interestPart','total'].includes(key)) return value.toLocaleString('ru-RU',{minimumFractionDigits:2,maximumFractionDigits:2});
  if (/^(createdAt|startedAt|timestamp)$/.test(key)) return new Date(value).toLocaleString('ru-RU');
  if (/^(birthDate|expiresOn|dueDate|periodFrom|periodTo)$/.test(key)) return String(value).split('-').reverse().join('.');
  return String(label(value));
}
export function details(data) {
  const wrap=node('div');
  const dl = node('dl','details');
  const ids=node('dl','details');
  for (const [key, value] of Object.entries(data || {})) {
    const dd=node('dd','',valueText(value,key));
    if (typeof value==='string' && /^[\da-f]{8}(-[\da-f]{4}){3}-[\da-f]{12}$/i.test(value)) dd.append(button('Копировать',async()=>{await navigator.clipboard.writeText(value);toast('ID скопирован');}));
    const target=(/^(id|.*Id)$/.test(key)) ? ids : dl;
    target.append(node('dt','',labels[key] || key),dd);
  }
  if(dl.children.length)wrap.append(dl);
  if(ids.children.length){const more=node('details','identifiers');more.append(node('summary','','Идентификаторы записи'),ids);wrap.append(more);}
  return wrap;
}
export function table(rows, columns, actions) {
  if (!rows.length) return message('Записей пока нет.', 'empty');
  const wrap = node('div','table-wrap'); wrap.tabIndex = 0;
  const t = node('table'); const head = node('thead'); const hr = node('tr');
  for (const col of columns) {const th = node('th','', labels[col] || col); th.scope='col'; hr.append(th);}
  if (actions) hr.append(node('th','','Действия'));
  head.append(hr); const body = node('tbody');
  for (const row of rows) {
    const tr = node('tr');
    for (const col of columns) {
      const td = node('td', /Id$|^id$/.test(col) ? 'identifier' : '');
      if (col === 'status') td.append(node('span','badge ' + (/REJECTED|FAILED|BLOCKED/.test(row[col]) ? 'bad' : ''), valueText(row[col],col)));
      else td.textContent = valueText(row[col],col);
      tr.append(td);
    }
    if (actions) {const td = node('td','row-actions'); td.append(...actions(row)); tr.append(td);}
    body.append(tr);
  }
  t.append(head,body); wrap.append(t); return wrap;
}
export function section(parent,title) {const el = node('section','panel'); el.append(node('h2','',title)); parent.append(el); return el;}
export function modal(title, content) {
  const target = $('#dialog-content'); target.replaceChildren(node('h2','',title),content);
  if (!$('#dialog').open) $('#dialog').showModal();
}
export const f = (name, title, type='text', options={}) => ({name, title, type, ...options});
export const uuid = (name,title, options={}) => f(name,title,'text',{pattern:'[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}',placeholder:'xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx',...options});
export const amount = (name='amount', title='Сумма', options={}) => f(name,title,'decimal',{min:'0.01',step:'0.01',...options});
export const currency = (name='currency', title='Валюта') => f(name,title,'select',{options:['MDL','EUR','USD']});
export function form(fields, submit, action, initial={}) {
  const el = node('form','form');
  const grid = node('div','form-grid');
  const controls = new Map();
  fields.forEach(spec => {
    const group = node('label','field'); group.append(node('span','',spec.title));
    const control = node(spec.type === 'select' ? 'select' : 'input');
    control.name = spec.name;
    control.id='field-'+(++form.counter);
    if (spec.type === 'select') {
      for (const option of spec.options || []) {
        const [value, text] = Array.isArray(option) ? option : [option, label(option)];
        const opt = node('option','',text); opt.value=value; control.append(opt);
      }
    } else {
      control.type = ['decimal','integer'].includes(spec.type) ? 'number' : spec.type;
      if (spec.type === 'decimal') control.inputMode='decimal';
    }
    for (const prop of ['min','max','step','pattern','placeholder','maxLength','minLength','autocomplete']) if (spec[prop] !== undefined) control.setAttribute(prop,spec[prop]);
    if (spec.type === 'integer') control.step='1';
    control.required = spec.required !== false && spec.type !== 'checkbox';
    if (spec.type === 'checkbox') control.checked = initial[spec.name] ?? spec.value ?? false;
    else control.value = initial[spec.name] ?? spec.value ?? control.value;
    group.append(control);
    const fieldError=node('small','field-error');fieldError.id=control.id+'-error';control.setAttribute('aria-describedby',fieldError.id);
    control.addEventListener('invalid',()=>{fieldError.textContent=control.validationMessage;control.setAttribute('aria-invalid','true');});
    control.addEventListener('input',()=>{fieldError.textContent='';control.removeAttribute('aria-invalid');});
    group.append(fieldError);
    if (spec.hint) group.append(node('small','muted',spec.hint));
    grid.append(group); controls.set(spec.name,control);
  });
  const error = node('div','form-feedback'); error.setAttribute('role','status'); error.setAttribute('aria-live','polite');
  const send = node('button','',submit); send.type='submit';
  el.append(grid,error,send);
  el.addEventListener('submit', async event => {
    event.preventDefault(); if (send.disabled) return;
    error.replaceChildren();
    const data = {};
    try {
      for (const spec of fields) {
        const input = controls.get(spec.name);
        const value = input.type === 'password' ? input.value : input.value.trim();
        if (!value && spec.required === false) continue;
        data[spec.name] = spec.type === 'checkbox' ? input.checked : spec.type === 'decimal' ? new Decimal(value) : spec.type === 'integer' ? Number(value) : value;
      }
      const elements = [...el.elements]; elements.forEach(e => e.disabled=true);
      send.textContent='Ожидание ответа…';
      try {await action(data,error,el);} finally {elements.forEach(e => e.disabled=false); send.textContent=submit;}
    } catch (err) {
      if(err.code==='VALIDATION_ERROR') {
        for (const spec of fields) {
          const part=err.message.split(';').find(p=>p.trim().startsWith(spec.name+':'));
          if(part) {const control=controls.get(spec.name);document.getElementById(control.id+'-error').textContent=part.trim().slice(spec.name.length+1).trim();control.setAttribute('aria-invalid','true');}
        }
      }
      error.replaceChildren(message(`${err.message}${err.code ? ` (${err.code})` : ''}`,'error'));
    }
  });
  return el;
}
form.counter=0;
export async function load(parent, work) {
  const target = node('div'); parent.append(target); target.append(message('Загрузка…','loading'));
  try {const content = await work(); target.replaceChildren(content);} catch (error) {
    target.replaceChildren(message(error.message,'error'), button('Повторить загрузку', async () => {target.remove(); await load(parent,work);}));
  }
  return target;
}
$('#close-dialog').addEventListener('click', () => $('#dialog').close());
