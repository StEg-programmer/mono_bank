import {request, query} from './api.js';
import {money,unresolved} from './operations.js';
import {node, button, message, details, table, section, modal, form, f, uuid, amount, currency, load, valueText} from './ui.js';

export const info = row => button('Подробности', () => modal('Подробности записи',details(row)));
export function edit(title, fields, url, {method='POST', initial={}, monetary=false, keyRequired=true, refresh=()=>{}, transform=v=>v, note='', confirm=false}={}) {
  const box = node('div');
  if (note) box.append(message(note));
  box.append(form(fields, monetary ? 'Отправить операцию' : 'Сохранить', async (data, feedback, formEl) => {
    const body = transform(data);
    const humanSummary={};
    if (monetary || confirm) {
      const approval=node('div','confirmation');approval.append(node('h3','','Проверьте и подтвердите'),message(note || title));
      const summary=node('dl','details');
      for (const spec of fields) {
        const input=formEl.elements.namedItem(spec.name);
        const value=spec.type==='select' ? input.selectedOptions[0]?.textContent : spec.type==='checkbox' ? (data[spec.name]?'Да':'Нет') : input.value;
        humanSummary[spec.title]=value || '—';
        summary.append(node('dt','',spec.title),node('dd','',value || '—'));
      }
      approval.append(summary);
      const accepted=await new Promise(resolve=>{
        const dialog=document.querySelector('#dialog');
        const cancel=()=>resolve(false);
        const finish=value=>{dialog.removeEventListener('close',cancel);resolve(value);};
        dialog.addEventListener('close',cancel,{once:true});
        approval.append(button('Подтвердить отправку',()=>finish(true),false),button('Вернуться к форме',()=>finish(false)));
        feedback.replaceChildren(approval);
      });
      if(!accepted){feedback.replaceChildren();return;}
      feedback.replaceChildren(message('Запрос отправлен. Ожидаем подтверждение…','loading'));
    }
    let result;
    try {
      result = monetary ? (await money({label:title,url,body,keyRequired,summary:humanSummary,note})).result : await request(url,{method,body});
    } catch(error) {
      if(monetary && unresolved()) {
        feedback.replaceChildren(message(error.message + ' Исходные параметры и ключ сохранены. Повторите сохранённый запрос вручную.','error'),button('К ручному повтору',()=>{document.querySelector('#dialog').close();location.hash='#operations';}));
        return;
      }
      throw error;
    }
    const rejected = result?.status === 'REJECTED' || result?.status === 'DISBURSEMENT_FAILED';
    feedback.replaceChildren(message(rejected ? 'Сервер отклонил операцию. Причина указана ниже.' : 'Сервер подтвердил запрос.',rejected ? 'error' : 'success'),details(result));
    // One submitted modal cannot be accidentally used to initiate the same action again.
    formEl.addEventListener('submit', e => e.preventDefault(), {capture:true});
    formEl.replaceChildren(feedback);
    await refresh();
  },initial));
  modal(title,box);
}
export function confirmAction(title,url,{method='PATCH',monetary=false,refresh=()=>{},note=''}={}) {
  const box = node('div'); box.append(message(note || 'Подтвердите действие. Оно будет отправлено на сервер.'));
  const action = button('Подтвердить', async () => {
    try {
      const result = monetary ? (await money({label:title,url,keyRequired:false,note})).result : await request(url,{method});
      box.replaceChildren(message(result?.status === 'REJECTED' ? 'Отклонено сервером' : 'Запрос подтверждён сервером',result?.status === 'REJECTED' ? 'error':'success'),details(result));
      await refresh();
    } catch(error) {
      feedback.replaceChildren(message(error.message + (error.code ? ` (${error.code})` : ''),'error'));
      // For unknown money results retry is available only from the preserved journal.
      if (monetary) {action.remove();feedback.append(button('К денежным запросам',()=>{document.querySelector('#dialog').close();location.hash='#operations';}));}
    }
  },false);
  const feedback = node('div'); box.append(feedback,action); modal(title,box);
}
export async function resourceHistory(title,url,columns) {
  const box = node('div'); modal(title,box);
  await load(box, async () => table(await request(url),columns,row => [info(row)]));
}
export const accountFields = rows => rows.map(a => [a.id,`${a.currency} · ${a.accountNumber} · ${valueText(a.balance)} · ${a.status}`]);
export const accountSelect = (rows,name='accountId',title='Счёт') => rows.length ? f(name,title,'select',{options:accountFields(rows)}) : uuid(name,title);

export async function accounts(ctx) {
  const {root,employee,refresh} = ctx;
  if (employee) {
    const p = section(root,'Найти счёт');
    p.append(message('Публичного списка счетов клиента нет. Укажите ID счёта, полученный от клиента или из связанной карты, заявки либо кредита.'));
    p.append(form([uuid('id','ID счёта')],'Показать счёт',async ({id},out) => {
      const account = await request(`/api/accounts/${id}`);
      out.replaceChildren(accountCard(account,ctx));
    }));
    return;
  }
  const p = section(root,'Мои счета');
  p.append(button('Открыть счёт', () => edit('Открыть счёт',[currency()],'/api/accounts',{refresh}),false));
  await load(p, async () => {
    const rows = await request('/api/accounts');
    if (!rows.length) return message('У вас пока нет счетов. Откройте первый счёт в MDL, EUR или USD.','empty');
    const grid = node('div','card-grid'); rows.forEach(a => grid.append(accountCard(a,ctx))); return grid;
  });
}
function accountCard(account,ctx) {
  const card = node('article','account-card');
  card.append(node('h3','',`Счёт · ${account.currency}`),node('span','badge',valueText(account.status)),node('div','balance',`${valueText(account.balance,'balance')} ${account.currency}`),node('p','',account.accountNumber));
  const actions = node('div','toolbar');
  actions.append(button('История', () => transactionHistory(account.id)),info(account));
  if (ctx.employee) actions.append(button('Пополнить', () => edit('Пополнение счёта',[amount('amount',`Сумма, ${account.currency}`)],`/api/accounts/${account.id}/deposit`,{monetary:true,refresh:ctx.refresh,note:`Из кассы банка на счёт ${account.accountNumber}, валюта ${account.currency}.`}),false));
  card.append(actions); return card;
}
function transactionHistory(accountId) {
  const box = node('div'); const out = node('div');
  const show = async filters => {
    out.replaceChildren();
    await load(out, async () => table(await request('/api/transactions'+query({accountId,...filters})),['createdAt','type','amount','currency','targetAmount','targetCurrency','description'], row=>[info(row)]));
  };
  box.append(form([f('from','С даты','date',{required:false}),f('to','По дату','date',{required:false})],'Применить период',async values => {
    if (values.from && values.to && values.from > values.to) throw new Error('Начало периода должно быть раньше окончания.');
    await show(values);
  }),out);
  modal('История операций по счёту',box); return show({});
}
export async function transfers(ctx) {
  const p = section(ctx.root,'Перевод и обмен');
  p.append(message('При неизвестном результате откройте «Денежные запросы» и повторите сохранённый запрос. Не начинайте новый перевод.'));
  await load(p,async () => {
    const rows = await request('/api/accounts'); const box=node('div','toolbar');
    if (!rows.length) return message('Сначала откройте счёт.','empty');
    box.append(button('Перевести',()=>edit('Перевод',[accountSelect(rows,'sourceAccountId','Счёт списания'),uuid('targetAccountId','ID счёта получателя'),amount(),f('description','Назначение','text',{required:false,maxLength:255})],'/api/transfers',{monetary:true,refresh:ctx.refresh,note:'Для перевода нужны счета в одной валюте. Получателем может быть другой клиент.'}),false));
    box.append(button('Обменять валюту',()=>edit('Обмен валют',[accountSelect(rows,'sourceAccountId','Счёт списания'),accountSelect(rows,'targetAccountId','Свой счёт зачисления'),amount('amount','Сумма в валюте списания')],'/api/transfers/exchange',{monetary:true,refresh:ctx.refresh,note:'Обмен возможен только между своими счетами в разных валютах. Итоговый курс определяет сервер.'}),false));
    return box;
  });
  await rates(ctx);
}
export async function rates(ctx) {
  const p = section(ctx.root,'Курсы валют');
  await load(p,async()=>table(await request('/api/currencies'),['code','name','active']));
  p.append(form([currency('base','Исходная валюта'),currency('quote','Валюта получения')],'Показать курс',async (data,out)=>{
    out.replaceChildren(details(await request('/api/currencies/rates'+query(data))));
  }));
  if (ctx.employee) p.append(button('Установить курс',()=>edit('Установить курс',[currency('base','Исходная валюта'),currency('quote','Валюта получения'),amount('rate','Курс',{step:'0.00000001',min:'0.00000001'})],'/api/currencies/rates',{refresh:ctx.refresh}),false));
}
export async function cards(ctx) {
  const p = section(ctx.root,ctx.employee ? 'Карты выбранного клиента':'Виртуальные карты');
  if (ctx.employee && !ctx.target) {p.append(message('Сначала выберите клиента.')); return;}
  if (!ctx.employee) p.append(button('Выпустить карту',async()=>{
    const rows=await request('/api/accounts');
    edit('Выпуск виртуальной карты',[accountSelect(rows)],'/api/cards',{refresh:ctx.refresh,note:'Виртуальная карта привязывается к вашему активному счёту. Реальных PAN и CVV нет.'});
  },false));
  await load(p,async()=>table(await request('/api/cards'+ctx.targetQuery()),['cardNumber','holderName','status','expiresOn'],row=>[
    info(row),
    button('Платежи',()=>resourceHistory('История оплат',`/api/cards/${row.id}/payments`,['createdAt','amount','currency','merchant','status'])),
    ...(ctx.employee ? (row.status==='BLOCKED' ? [button('Разблокировать',()=>confirmAction('Разблокировать карту',`/api/cards/${row.id}/unblock`,{refresh:ctx.refresh}))] : []) : [
      ...(row.status==='ACTIVE' ? [button('Заблокировать',()=>confirmAction('Заблокировать карту',`/api/cards/${row.id}/block`,{refresh:ctx.refresh}))] : []),
      ...(row.status==='ACTIVE' ? [button('Оплатить',async()=>{
        const account=await request(`/api/accounts/${row.accountId}`);
        edit('Оплата картой',[amount('amount',`Сумма, ${account.currency}`),f('merchant','Продавец','text',{maxLength:200})],`/api/cards/${row.id}/payments`,{monetary:true,refresh:ctx.refresh,note:`Карта ${row.cardNumber}, счёт ${account.accountNumber}, валюта ${account.currency}.`});
      },false)] : []),
    ])
  ]));
}
export async function documents(ctx) {
  const p = section(ctx.root,'Документы');
  if (ctx.employee && !ctx.target) {p.append(message('Сначала выберите клиента.')); return;}
  if (!ctx.employee) {
    const actions=node('div','toolbar');
    actions.append(button('Создать выписку',async()=>{
      const accounts=await request('/api/accounts');
      if(!accounts.length)throw new Error('Сначала откройте счёт.');
      edit('Выписка по счёту',[accountSelect(accounts,'sourceId','Счёт для выписки'),f('from','С даты','date'),f('to','По дату','date')],'/api/documents',{refresh:ctx.refresh,note:'Период включает обе даты и не должен превышать 31 календарный день.',transform:v=>{
      const days=(Date.parse(v.to)-Date.parse(v.from))/86400000+1;
      if (days<1 || days>31) throw new Error('Выберите период от 1 до 31 дня.');
      return {type:'STATEMENT',...v};
    }});
    },false));
    actions.append(button('Кредитный договор',async()=>{
      const loans=await request('/api/credits/loans');
      if(!loans.length)throw new Error('У вас ещё нет кредита для создания договора.');
      edit('Кредитный договор',[f('sourceId','Кредит','select',{options:loans.map((l,i)=>[l.id,`Кредит ${i+1} · ${l.principal} MDL · ${l.annualRate}% · ${valueText(l.startedAt,'startedAt')}`])})],'/api/documents',{refresh:ctx.refresh,transform:v=>({type:'CREDIT_AGREEMENT',...v})});
    })); p.append(actions);
  }
  await load(p,async()=>table(await request('/api/documents'+ctx.targetQuery()),['type','periodFrom','periodTo','createdAt'],row=>[
    button('Скачать PDF',async()=>{
      const blob=await request(`/api/documents/${row.id}/pdf`,{binary:true});
      const url=URL.createObjectURL(blob); const a=node('a'); a.href=url; a.download=`minibank-${row.type}-${row.id}.pdf`;
      document.body.append(a); a.click(); a.remove(); setTimeout(()=>URL.revokeObjectURL(url),60000);
    }),info(row)
  ]));
}
export async function notifications(ctx) {
  const p=section(ctx.root,'Уведомления');
  await load(p,async()=>{
    const rows=await request('/api/notifications'); const box=node('div');
    if (!rows.length) return message('Новых уведомлений нет.','empty');
    rows.forEach(row=>{
      const article=node('article','notification'); article.append(node('h3','',row.title),node('p','',row.text),node('small','muted',`${valueText(row.createdAt,'createdAt')} · ${row.read ? 'Прочитано':'Не прочитано'} · Email: ${valueText(row.emailStatus)}`));
      if (!row.read) article.append(button('Отметить прочитанным',async()=>{await request(`/api/notifications/${row.id}/read`,{method:'PATCH'}); await ctx.refresh();}));
      box.append(article);
    }); return box;
  });
}
