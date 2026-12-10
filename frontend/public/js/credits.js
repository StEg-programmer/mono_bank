import {request} from './api.js';
import {node, button, message, table, section, form, f, uuid, amount, load, details} from './ui.js';
import {edit,confirmAction,info,resourceHistory,accountSelect} from './banking.js';

const productFields=[f('code','Код продукта','text',{maxLength:40}),f('name','Название','text',{maxLength:200}),amount('annualRate','Ставка, % годовых',{min:0,max:100,step:'0.0001'}),amount('minAmount','Сумма от, MDL'),amount('maxAmount','Сумма до, MDL'),f('minTerm','Срок от, мес.','integer',{min:1,max:600}),f('maxTerm','Срок до, мес.','integer',{min:1,max:600}),f('active','Доступен для подачи заявок','checkbox')];
const productBody = v => {
  if (Number(v.minAmount.value)>Number(v.maxAmount.value) || v.minTerm>v.maxTerm) throw new Error('Минимум не должен превышать максимум.');
  return v;
};
export async function products(ctx) {
  const p=section(ctx.root,'Кредитные продукты');
  p.append(message('Суммы кредитов и платежей указаны в MDL. Ставка — годовая.'));
  if (ctx.employee) p.append(button('Создать продукт',()=>edit('Создать продукт',productFields,'/api/credits/products',{initial:{active:true},refresh:ctx.refresh,transform:productBody}),false));
  await load(p,async()=>{
    const rows=await request('/api/credits/products');
    return table(rows,['name','annualRate','minAmount','maxAmount','minTerm','maxTerm','active'],row=>[
      info(row),ctx.employee ? button('Изменить',()=>edit('Изменить продукт',productFields,`/api/credits/products/${row.id}`,{method:'PUT',initial:row,refresh:ctx.refresh,transform:productBody})) : button('Подать заявку',async()=>{
        const accounts=await request('/api/accounts');
        edit(`Заявка: ${row.name}`,[accountSelect(accounts.filter(a=>a.currency==='MDL')),
          amount('amount','Сумма кредита, MDL',{min:row.minAmount,max:row.maxAmount}),
          f('termMonths','Срок в месяцах','integer',{min:row.minTerm,max:row.maxTerm})],'/api/credits/applications',{
            refresh:ctx.refresh,transform:v=>({productId:row.id,...v}),confirm:true,
            note:`Ставка ${row.annualRate}% годовых. Нужны верификация, подтверждённый доход и собственный счёт MDL. Решение принимает сервер.`
          });
      },false)
    ].filter((_,i)=>ctx.employee || row.active || i===0));
  });
}
export async function applications(ctx) {
  const p=section(ctx.root,ctx.employee ? 'Заявки на кредит':'Мои заявки');
  await load(p,async()=>{
    const rows=await request('/api/credits/applications');
    const box=node('div'); let customers=[];
    if (ctx.employee) {try {customers=await request('/api/customers');} catch {box.append(message('Не удалось загрузить имена клиентов. ID доступны в подробностях.'));}}
    const withNames=rows.map(r=>({...r,client:customers.find(c=>c.id===r.customerId) ? `${customers.find(c=>c.id===r.customerId).firstName} ${customers.find(c=>c.id===r.customerId).lastName}` : 'Клиент'}));
    const results=node('div');
    const display = filter => {
      const filtered=withNames.filter(r=>(!filter || r.status===filter) && (!ctx.employee || !ctx.target || r.customerId===ctx.target));
      results.replaceChildren(table(filtered,[...(ctx.employee ? ['client']:[]),'productName','amount','termMonths','status','createdAt'],row=>[
        info(row),...(ctx.employee ? [
          ...(['UNDER_REVIEW','DISBURSING'].includes(row.status) ? [button(row.status==='DISBURSING' ? 'Повторить одобрение':'Одобрить',async()=>{
            const account=await request(`/api/accounts/${row.accountId}`);
            confirmAction('Одобрить заявку',`/api/credits/applications/${row.id}/approve`,{method:'POST',monetary:true,refresh:ctx.refresh,note:`Клиент: ${row.client}. Выдача из банка на счёт ${account.accountNumber}: ${row.amount} MDL, ${row.termMonths} мес., ${row.annualRate}% годовых. При неизвестном результате повторяется эта же заявка.`});
          })]:[]),
          ...(row.status==='UNDER_REVIEW' ? [button('Отклонить',()=>edit('Отклонить заявку',[f('reason','Причина отказа','text',{maxLength:500})],`/api/credits/applications/${row.id}/reject`,{refresh:ctx.refresh,confirm:true,note:`Заявка на ${row.amount} MDL. Клиент увидит причину отказа.`}))]:[])
        ]:[])
      ]));
    };
    const filter=form([f('status','Статус','select',{options:[['','Все статусы'],'UNDER_REVIEW','REJECTED','DISBURSING','APPROVED','DISBURSEMENT_FAILED'],required:false})],'Применить',async v=>display(v.status));
    box.append(filter,results); display(); return box;
  });
}
export async function loans(ctx) {
  const p=section(ctx.root,ctx.employee ? 'Кредиты выбранного клиента':'Мои кредиты');
  if (ctx.employee && !ctx.target) {p.append(message('Выберите клиента для просмотра кредитов.'));return;}
  await load(p,async()=>table(await request('/api/credits/loans'+ctx.targetQuery()),['principal','annualRate','monthlyPayment','remainingDebt','status','startedAt'],row=>[
    info(row),
    button('График',()=>resourceHistory('График платежей',`/api/credits/loans/${row.id}/schedule`,['number','dueDate','principalPart','interestPart','total','paid'])),
    button('Погашения',()=>resourceHistory('История погашений',`/api/credits/loans/${row.id}/repayments`,['createdAt','amount','status'])),
    ...(!ctx.employee && row.status==='ACTIVE' ? [button('Погасить платёж',async()=>{
      const schedule=await request(`/api/credits/loans/${row.id}/schedule`);
      const next=schedule.find(s=>!s.paid);
      if (!next) throw new Error('В графике нет неоплаченных платежей.');
      const accounts=await request('/api/accounts');
      edit('Погасить ближайший платёж',[accountSelect(accounts.filter(a=>a.currency==='MDL'),'sourceAccountId','Счёт списания')],`/api/credits/loans/${row.id}/repayments`,{
        monetary:true,refresh:ctx.refresh,note:`Со своего счёта в погашение кредита на ${row.principal} MDL. Платёж №${next.number} от ${next.dueDate}: ${next.total} MDL. Сумму ближайшего платежа окончательно определяет сервер. Частичное погашение не поддерживается.`
      });
    },false)]:[])
  ]));
}
export async function credits(ctx) {
  const tabs=node('div','toolbar'); tabs.setAttribute('role','navigation'); tabs.setAttribute('aria-label','Разделы кредитов');
  for (const [key,text] of [['products','Продукты'],['applications','Заявки'],['loans','Кредиты']]) tabs.append(button(text,()=>ctx.go('credits',key),ctx.tab!==key));
  ctx.root.append(tabs);
  await ({products,applications,loans}[ctx.tab] || products)(ctx);
}
