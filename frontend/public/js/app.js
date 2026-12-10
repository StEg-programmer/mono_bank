import {auth,request,query} from './api.js';
import {mine,money,unresolved} from './operations.js';
import {node,$,button,message,details,table,section,modal,form,f,uuid,load,toast,valueText} from './ui.js';
import {accounts,transfers,cards,documents,notifications,info} from './banking.js';
import {credits} from './credits.js';
import {customers,profile,limits,settings,audit} from './employee.js';

const iconPaths={home:'M3 10 12 3l9 7M5 9v12h5v-7h4v7h5V9',accounts:'M3 7h18v14H3zM3 7l9-4 9 4M7 11v6m5-6v6m5-6v6',transfers:'M3 7h17m-4-4 4 4-4 4M21 17H4m4-4-4 4 4 4',cards:'M3 5h18v14H3zM3 10h18M6 15h4',credits:'M4 3h16v18H4zM8 8h8M8 12h8M8 16h4',documents:'M5 3h9l5 5v13H5zM14 3v6h5M8 13h8m-8 4h6',notifications:'M5 17V9a7 7 0 0 1 14 0v8l2 2H3zM9 22h6',profile:'M16 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0M4 22v-3a8 8 0 0 1 16 0v3',customers:'M14 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0M2 21v-3a8 8 0 0 1 16 0v3M18 3a4 4 0 0 1 0 8m2 3a6 6 0 0 1 2 5v2',settings:'M4 6h16M4 12h16M4 18h16M8 3v6m8 0v6m-8 0v6',audit:'M5 3h14v18H5zM8 7h8M8 12h8M8 17h5',operations:'M3 12a9 9 0 1 0 3-7M3 3v5h5M12 7v5l3 2',limits:'M4 5h16M4 12h16M4 19h16M9 3v4m6 3v4m-7 3v4'};
function icon(name) {
  const svg=document.createElementNS('http://www.w3.org/2000/svg','svg');
  svg.setAttribute('viewBox','0 0 24 24');svg.setAttribute('aria-hidden','true');
  const path=document.createElementNS(svg.namespaceURI,'path');path.setAttribute('d',iconPaths[name] || iconPaths.home);
  svg.append(path);return svg;
}
const titles={home:'Главная',accounts:'Счета',transfers:'Переводы и обмен',cards:'Карты',credits:'Кредиты',documents:'Документы',notifications:'Уведомления',profile:'Профиль',limits:'Лимиты операций',operations:'Денежные запросы',customers:'Клиенты',settings:'Настройки банка',audit:'Аудит'};
let generation=0;
let expiryTimer;
function route() {
  const [page,search='']=location.hash.slice(1).split('?');
  return {page:page || 'home',params:new URLSearchParams(search)};
}
function go(page,tab,customer=route().params.get('customer')) {
  const search=query({tab,customer});
  const next='#'+page+search;
  if (location.hash===next) render(); else location.hash=next;
}
function setExpiry() {
  clearTimeout(expiryTimer);
  if (!auth.get()?.expiresAt) return;
  const remaining=auth.get().expiresAt-Date.now();
  if (remaining<=0) {auth.clear(); render(); return;}
  expiryTimer=setTimeout(()=>{
    auth.clear();$('#dialog').close();render();toast('Сессия истекла. Войдите снова. Незавершённые денежные запросы сохранены.',true);
  },Math.min(remaining,2147483647));
}
async function signIn(data,register=false) {
  const result=await request(`/api/auth/${register?'register':'login'}`,{method:'POST',body:data,anonymous:true});
  if (!['CUSTOMER','EMPLOYEE'].includes(result.role) || !result.token || !result.userId) throw new Error('Некорректный ответ авторизации.');
  auth.set({...result,email:data.email,expiresAt:Date.now()+result.expiresInSeconds*1000});
  setExpiry();location.hash='#home';await render();
}
function login(register=false) {
  const shell=node('div','auth-shell');const intro=node('aside','auth-intro');
  const brand=node('div','brand','Mini');brand.append(node('span','','Bank'));
  intro.append(brand,node('h1','','Ваш банк. Всё под рукой.'),node('p','','Счета, переводы, карты и кредиты — в одном личном кабинете.'),node('small','','Учебный банк · MDL / EUR / USD'));
  const content=node('main','auth-content');content.id='content';
  content.append(node('div','eyebrow','Добро пожаловать'),node('h1','',register?'Создать аккаунт':'Войти в MiniBank'),message(register?'После регистрации откроется кабинет клиента.':'Используйте email и пароль клиента или сотрудника. Роль определяется банком.'));
  const fields=[f('email','Электронная почта','email',{maxLength:254,autocomplete:'username'}),f('password','Пароль','password',{minLength:register?8:1,maxLength:72,autocomplete:register?'new-password':'current-password'})];
  if (register) fields.push(f('firstName','Имя','text',{maxLength:100,autocomplete:'given-name'}),f('lastName','Фамилия','text',{maxLength:100,autocomplete:'family-name'}),f('birthDate','Дата рождения','date',{max:new Date(Date.now()-86400000).toISOString().slice(0,10)}),f('phone','Телефон','tel',{maxLength:30,autocomplete:'tel'}));
  content.append(form(fields,register?'Зарегистрироваться':'Войти',async data=>signIn(data,register)),button(register?'Уже есть аккаунт? Войти':'Нет аккаунта? Зарегистрироваться',()=>{location.hash=register?'#login':'#register';}),node('small','muted','Пароль не сохраняется приложением. При сетевом сбое регистрации попробуйте войти с указанными данными перед повторной регистрацией.'));
  shell.append(intro,content);$('#app').replaceChildren(shell);
}
async function home(ctx) {
  if (ctx.employee) {
    const p=section(ctx.root,'Рабочее место сотрудника');
    p.append(message('Выберите клиента для проверки профиля, просмотра карт, кредитов и документов. Счёт можно найти по его ID.'));
    const actions=node('div','toolbar');
    for (const [page,title,tab] of [['customers','Найти клиента'],['credits','Заявки на кредит','applications'],['accounts','Найти счёт'],['audit','Журнал аудита']]) actions.append(button(title,()=>ctx.go(page,tab),false));
    p.append(actions);return;
  }
  const p=section(ctx.root,'Мои счета');
  const quick=node('div','toolbar');
  for (const [page,title] of [['accounts','Открыть счёт'],['transfers','Перевести или обменять'],['cards','Выпустить карту']]) quick.append(button(title,()=>ctx.go(page),page!=='transfers'));
  p.append(quick);
  let accountRows=[];
  await load(p,async()=>{
    accountRows=await request('/api/accounts');
    if (!accountRows.length) return message('Пока нет счетов. Откройте первый счёт и начните работу.','empty');
    const grid=node('div','card-grid');
    accountRows.forEach(a=>{
      const card=node('article','account-card');card.append(node('h3','',`${a.currency} · ${valueText(a.status)}`),node('div','balance',`${valueText(a.balance,'balance')} ${a.currency}`),node('p','',a.accountNumber),button('К счетам и истории',()=>ctx.go('accounts')));grid.append(card);
    }); return grid;
  });
  const recent=section(ctx.root,'Последние операции');
  await load(recent,async()=>{
    if (!accountRows.length) return message('История появится после открытия счёта и первых операций.','empty');
    const rows=[];let failures=0;
    for (const a of accountRows) {try {rows.push(...await request('/api/transactions'+query({accountId:a.id})));}catch{failures++;}}
    const unique=[...new Map(rows.map(r=>[r.id,r])).values()].sort((a,b)=>b.createdAt.localeCompare(a.createdAt)).slice(0,5);
    const box=node('div');if(failures)box.append(message('Часть истории не загрузилась. Полную историю можно повторно открыть в разделе счетов.','error'));
    box.append(table(unique,['createdAt','type','amount','currency','description'],r=>[info(r)]));return box;
  });
  const notices=section(ctx.root,'Последние уведомления');
  await load(notices,async()=>{
    const rows=await request('/api/notifications');const box=node('div');
    if(!rows.length) return message('Уведомлений пока нет.','empty');
    rows.slice(0,3).forEach(r=>{
      const item=node('article','notification');item.append(node('h3','',r.title),node('p','',r.text),node('small','muted',valueText(r.createdAt,'createdAt')));box.append(item);
    });box.append(button('Все уведомления',()=>ctx.go('notifications')));return box;
  });
}
async function journal(ctx) {
  const p=section(ctx.root,'Сохранённые денежные запросы');
  p.append(message('При неизвестном результате повторите именно сохранённый запрос. Параметры и ключ не меняются. Новый денежный запрос до подтверждения заблокирован. Журнал хранится в этом браузере, привязан к пользователю и остаётся после выхода. Не очищайте данные браузера до выяснения результата.'));
  const rows=mine().slice().reverse();
  if(!rows.length) {p.append(message('Денежных запросов из этого браузера ещё нет.','empty'));return;}
  rows.forEach(record=>{
    const item=node('article','journal-item');
    item.append(node('h3','',record.label),node('span','badge '+(record.state==='unknown'?'bad':''),valueText(record.state)),node('p','',record.message),node('small','muted',new Date(record.createdAt).toLocaleString('ru-RU')));
    const disclosure=node('details');disclosure.append(node('summary','','Исходный запрос и ключ'));
    disclosure.append(node('pre','',`${record.url}\nIdempotency-Key: ${record.key || 'не требуется: повтор по ID заявки'}\n${record.body || 'Без тела'}`));
    if(record.result)disclosure.append(details(record.result));item.append(disclosure);
    // Replay of a confirmed record also allows a user to verify the server's idempotent response.
    if (record.state!=='rejected') item.append(button(record.state==='confirmed'?'Повторить подтверждённый запрос':'Повторить исходный запрос',()=>{
      const box=node('div');box.append(node('h3','',record.label),message('Будут отправлены сохранённые параметры и тот же ключ. Новый ключ не создаётся.'));
      if(record.note)box.append(message(record.note));
      box.append(details(record.summary || JSON.parse(record.body || '{}')));
      const result=node('div');const send=button('Отправить тот же запрос',async()=>{
        try {const reply=await money({},record);result.replaceChildren(message(reply.record.message,reply.record.state==='confirmed'?'success':'error'),details(reply.result));send.remove();await ctx.refresh();}
        catch(error){result.replaceChildren(message(error.message,'error'));send.remove();await ctx.refresh();}
      },false);box.append(result,send);modal('Подтверждение ручного повтора',box);
    }));
    p.append(item);
  });
}
async function render() {
  const id=++generation;
  const current=route();
  if(!auth.get()) {login(current.page==='register');return;}
  const employee=auth.get().role==='EMPLOYEE';
  const pages=employee ? ['home','customers','accounts','cards','credits','documents','settings','audit','operations'] : ['home','accounts','transfers','cards','credits','documents','notifications','profile','limits','operations'];
  const page=pages.includes(current.page)?current.page:'home';
  let target=employee ? current.params.get('customer') || '' : '';
  if(target && !/^[\da-f]{8}(-[\da-f]{4}){3}-[\da-f]{12}$/i.test(target)) target='';
  const layout=node('div','layout');const sidebar=node('aside','sidebar');const brand=node('div','brand','Mini');brand.append(node('span','','Bank'));
  const toggle=button('Меню',()=>{const open=sidebar.classList.toggle('open');toggle.setAttribute('aria-expanded',String(open));});toggle.className='mobile-toggle';toggle.setAttribute('aria-expanded','false');toggle.setAttribute('aria-controls','main-navigation');brand.append(toggle);sidebar.append(brand,node('small','muted',employee?'Панель сотрудника':'Личный кабинет'));
  const nav=node('nav');nav.id='main-navigation';nav.setAttribute('aria-label','Основное меню');
  pages.forEach(key=>{
    const b=button(titles[key],()=>go(key,undefined,target));b.prepend(icon(key));
    if(key===page)b.setAttribute('aria-current','page');nav.append(b);
  });sidebar.append(nav);
  const notice=node('div','notice-count');
  const updateNotice=()=>{try {notice.textContent=unresolved()?'Есть запрос с неизвестным результатом':'';}catch(e){notice.textContent=e.message;}};
  updateNotice();sidebar.append(notice);
  const foot=node('footer');foot.append(node('div','',auth.get().email || 'MiniBank'),button('Выйти',()=>{
    auth.clear();clearTimeout(expiryTimer);$('#dialog').close();render();
  }));sidebar.append(foot);
  const main=node('main','main');main.id='content';
  const top=node('header','topbar');const heading=node('div');heading.append(node('div','eyebrow',employee?'Минибанк / сотрудник':'Минибанк / клиент'),node('h1','',titles[page]));
  top.append(heading,button('Обновить',render));main.append(top);
  if(employee) {
    const context=node('div','target');
    if(target) {
      const name=node('strong','','Загрузка имени клиента…');context.append(name,button('Карточка клиента',()=>go('customers','profile',target)),button('Сменить клиента',()=>go('customers',undefined,'')),button('Сбросить',()=>go(page,current.params.get('tab'),'')));
      request(`/api/customers/${target}`).then(c=>{name.textContent=`${c.firstName} ${c.lastName} · ${c.email}`;}).catch(()=>{name.textContent='Клиент не найден или сервис недоступен';});
    } else {
      context.append(node('strong','','Клиент не выбран'),button('Выбрать из списка',()=>go('customers',undefined,'')),button('Найти по ID',()=>{
        modal('Выбрать клиента',form([uuid('customerId','ID клиента')],'Выбрать',async ({customerId})=>{
          await request(`/api/customers/${customerId}`);$('#dialog').close();go(page,current.params.get('tab'),customerId);
        }));
      }));
    }
    main.append(context);
  }
  const root=node('div');main.append(root);layout.append(sidebar,main);$('#app').replaceChildren(layout);
  const ctx={root,employee,target,tab:current.params.get('tab') || (page==='credits'?'products':page==='settings'?'limits':''),refresh:render,
    targetQuery:()=>employee?query({customerId:target}):'',
    go:(key,tab)=>go(key,tab,target),selectCustomer:value=>{target=value;}};
  try {await ({home,accounts,transfers,cards,credits,documents,notifications,profile,limits,customers,settings,audit,operations:journal}[page])(ctx);}
  catch(error){if(id===generation)root.append(message(error.message,'error'));}
  updateNotice();
}
window.addEventListener('hashchange',()=>{ $('#dialog').close();render();});
window.addEventListener('session-expired',()=>{$('#dialog').close();render();toast('Сессия истекла. Войдите снова. Исходные денежные запросы сохранены.',true);});
window.addEventListener('storage',event=>{if(event.key==='minibank.operations.v1' && auth.get())render();});
window.addEventListener('operations-changed',()=>{
  const notice=$('.notice-count');if(notice) {try{notice.textContent=unresolved()?'Есть запрос с неизвестным результатом':'';}catch(error){notice.textContent=error.message;}}
});
if(auth.get()) {
  try {const me=await request('/api/auth/me');auth.set({...auth.get(),...me});setExpiry();}
  catch(error){if(error.status!==401)toast('Не удалось проверить сессию: '+error.message,true);}
}
render();
