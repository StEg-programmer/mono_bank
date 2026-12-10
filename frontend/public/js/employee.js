import {request,query} from './api.js';
import {node,button,message,details,table,section,form,f,uuid,amount,currency,load,modal} from './ui.js';
import {edit,confirmAction,info,rates} from './banking.js';

export async function customers(ctx) {
  if (ctx.target && ctx.tab==='profile') {
    const p=section(ctx.root,'Карточка клиента');
    await load(p,async()=>{
      const row=await request(`/api/customers/${ctx.target}`); const box=node('div');
      box.append(node('h3','',`${row.firstName} ${row.lastName}`),details(row));
      const toolbar=node('div','toolbar');
      toolbar.append(button('Верифицировать',()=>confirmAction('Верифицировать клиента',`/api/customers/${row.id}/verify`,{refresh:ctx.refresh,note:`Подтвердить проверку клиента ${row.firstName} ${row.lastName}?`}),false));
      toolbar.append(button('Финансовые данные',()=>edit('Финансовые данные',[amount('monthlyIncome','Доход в месяц, MDL',{min:0}),f('employmentStatus','Занятость','select',{options:['EMPLOYED','SELF_EMPLOYED','STUDENT','UNEMPLOYED','RETIRED']})],`/api/customers/${row.id}/financial`,{method:'PATCH',initial:row,refresh:ctx.refresh,confirm:true})));
      toolbar.append(button(row.status==='BLOCKED' ? 'Разблокировать':'Заблокировать',()=>edit('Изменение статуса клиента',[],`/api/customers/${row.id}/status`,{method:'PATCH',refresh:ctx.refresh,confirm:true,transform:()=>({status:row.status==='BLOCKED'?'ACTIVE':'BLOCKED'}),note:`${row.firstName} ${row.lastName}: ${row.status==='BLOCKED'?'разрешить':'заблокировать'} операции клиента.`})));
      for (const [page,title,tab] of [['accounts','Найти счёт'],['cards','Карты'],['credits','Заявки','applications'],['credits','Кредиты','loans'],['documents','Документы']]) toolbar.append(button(title,()=>ctx.go(page,tab)));
      box.append(toolbar); return box;
    }); return;
  }
  const p=section(ctx.root,'Клиенты банка');
  await load(p,async()=>{
    const rows=await request('/api/customers'); const box=node('div');
    const input=node('input','search'); input.placeholder='Поиск по имени, email, телефону или ID'; input.type='search'; input.setAttribute('aria-label','Поиск клиентов');
    const result=node('div');
    const display=()=>{
      const term=input.value.trim().toLocaleLowerCase('ru');
      const filtered=rows.filter(r=>[r.firstName,r.lastName,r.email,r.phone,r.id].join(' ').toLocaleLowerCase('ru').includes(term));
      result.replaceChildren(table(filtered,['firstName','lastName','email','status','verificationStatus'],row=>[
        button('Открыть клиента',()=>{ctx.selectCustomer(row.id);ctx.go('customers','profile');},false)
      ]));
    };
    input.addEventListener('input',display); box.append(input,message('Поиск выполняется по загруженному публичному списку клиентов.'),result);display();return box;
  });
}
export async function profile(ctx) {
  const p=section(ctx.root,'Личные данные');
  await load(p,async()=>{
    const row=await request('/api/customers/me'); const box=node('div');
    box.append(node('h3','',`${row.firstName} ${row.lastName}`),details(row),button('Редактировать профиль',()=>edit('Редактировать профиль',[f('firstName','Имя','text',{maxLength:100}),f('lastName','Фамилия','text',{maxLength:100}),f('phone','Телефон','tel',{maxLength:30})],'/api/customers/me',{method:'PATCH',initial:row,refresh:ctx.refresh}),false),message('Самостоятельно можно изменить имя, фамилию и телефон. Доход, занятость и верификацию обновляет сотрудник.'));
    return box;
  });
}
export async function limits(ctx) {
  const p=section(ctx.root,'Операционные лимиты');
  await load(p,async()=>table(await request('/api/limits/operations'),['currency','singleLimit','dailyLimit'],ctx.employee ? row=>[
    button('Изменить',()=>edit(`Лимиты ${row.currency}`,[amount('singleLimit','На одну операцию'),amount('dailyLimit','В сутки')],`/api/limits/operations/${row.currency}`,{method:'PUT',initial:row,refresh:ctx.refresh,confirm:true,transform:v=>{
      if (Number(v.singleLimit.value)>Number(v.dailyLimit.value)) throw new Error('Разовый лимит не должен превышать суточный.');return v;
    }}))
  ]:undefined));
  p.append(message('Лимиты заданы отдельно для каждой валюты. Проверку доступности конкретной операции выполняет сервер.'));
}
async function policy(ctx) {
  const p=section(ctx.root,'Кредитная политика');
  await load(p,async()=>{
    const row=await request('/api/limits/credit-policy'); const box=node('div');
    const fields=[f('minAge','Возраст от','integer',{min:0,max:120}),f('maxAge','Возраст до','integer',{min:1,max:120}),amount('minIncome','Минимальный доход',{min:0}),amount('incomeMultiplier','Множитель дохода',{min:0.01,max:1000}),amount('maxAmount','Максимальный кредит, MDL'),amount('maxPaymentShare','Максимальная доля платежа',{min:0.0001,max:1,step:0.0001})];
    box.append(details(row),button('Изменить политику',()=>edit('Кредитная политика',fields,'/api/limits/credit-policy',{method:'PUT',initial:row,refresh:ctx.refresh,confirm:true,transform:v=>{
      if (v.minAge>v.maxAge) throw new Error('Минимальный возраст не должен превышать максимальный.'); return v;
    }}),false)); return box;
  });
}
async function calculations(ctx) {
  const p=section(ctx.root,'История расчётов кредитного лимита');
  const out=node('div');
  const show=async data=>{out.replaceChildren();await load(out,async()=>table(await request('/api/limits/calculations'+query(data)),['createdAt','amount','termMonths','monthlyIncome','maxAmount','monthlyPayment','allowed','reasons'],row=>[info(row)]));};
  p.append(form([uuid('customerId','ID клиента (необязательно)',{required:false}),f('limit','Количество записей','integer',{min:1,max:100,value:20})],'Применить фильтр',show,{customerId:ctx.target}),out);
  await show({customerId:ctx.target,limit:20});
}
export async function settings(ctx) {
  const tabs=node('div','toolbar');
  for (const [key,title] of [['limits','Лимиты операций'],['policy','Кредитная политика'],['rates','Курсы валют'],['calculations','Расчёты лимита']]) tabs.append(button(title,()=>ctx.go('settings',key),ctx.tab!==key));
  ctx.root.append(tabs);await ({limits,policy,rates,calculations}[ctx.tab] || limits)(ctx);
}
export async function audit(ctx) {
  const p=section(ctx.root,'Журнал аудита'); const out=node('div');
  let filters={customerId:ctx.target || '',page:0,size:20};
  const show=async()=>{
    out.replaceChildren();await load(out,async()=>{
      const page=await request('/api/audit'+query(filters)); const box=node('div');
      box.append(table(page.content,['timestamp','serviceName','action','details'],row=>[info(row)]));
      const nav=node('div','toolbar');
      if (page.page>0) nav.append(button('Предыдущая',async()=>{filters.page--;await show();}));
      if ((page.page+1)*page.size<page.totalElements) nav.append(button('Следующая',async()=>{filters.page++;await show();}));
      box.append(message(`Страница ${page.page+1}. Всего записей: ${page.totalElements}.`),nav);return box;
    });
  };
  p.append(form([uuid('customerId','ID клиента',{required:false}),f('action','Действие, например TRANSFER_COMPLETED','text',{required:false}),f('from','С даты и времени','datetime-local',{required:false}),f('to','По дату и время','datetime-local',{required:false}),f('size','На странице','integer',{min:1,max:100,value:20})],'Применить фильтры',async data=>{
    if (data.from && data.to && data.from>data.to) throw new Error('Некорректный период.');
    filters={...data,page:0,from:data.from ? new Date(data.from).toISOString():undefined,to:data.to ? new Date(data.to).toISOString():undefined}; await show();
  },{customerId:ctx.target}),out);await show();
}
