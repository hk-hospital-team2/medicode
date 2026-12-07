/* 시안(ImJongSeo/ui)의 화면을 실제 서버 데이터에 연결한 것. 점검현황·약품마스터 조회는 서버 API, 나머지 탭은 기존 화면으로 안내한다. */
(function(){
"use strict";
const $=s=>document.querySelector(s), $$=s=>[...document.querySelectorAll(s)];
const esc=s=>String(s==null?'':s).replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
const fmt=n=>(+n||0).toLocaleString('ko-KR');
const sbmsg=t=>{$('#sb-msg').textContent=t};
const LINK={PRODUCT:'① 제품코드',REP:'②-1 대표코드',PACK_OK:'②-2 포장코드',PACK_CHECK:'②-2 확인 필요',NONE:'③ 연결 없음',MANUAL:'승인으로 바꿈'};
const linkLabel=m=>m?(LINK[m]||m):'연결 전';
const OLD={ // 아직 옮기지 않은 탭 → 기존 화면
  review:['점검대상 관리','/checks'],impact:['판갱신 비교','/std/versions'],log:['처리이력 조회','/history'],
  base:['기준판 관리','/std/versions'],set:['설정·계정','/settings'],acc:['점검 정확도','/checks/accuracy']};
let ME=null,VERS=[],RULES=[],OPEN=0,PAGE=1,PAGES=1,cur='home';

/* 서버 호출: 로그인이 풀렸으면 로그인 화면으로 */
async function api(url,opt){
  const r=await fetch(url,Object.assign({credentials:'same-origin',headers:{'Accept':'application/json'}},opt));
  if(r.redirected&&/\/login/.test(r.url)||r.status===401){location.href='/login';throw new Error('로그인이 필요합니다.')}
  if(!r.ok){let m='';try{m=(await r.json()).message}catch(e){}throw new Error(m||('요청에 실패했습니다('+r.status+').'))}
  return r.json();
}

/* 대화상자 */
function dialog(title,html,buttons){
  $('#dlg-t').textContent=title;$('#dlg-b').innerHTML=html;
  $('#dlg-btn').innerHTML=buttons.map((b,ix)=>`<button class="b" data-ix="${ix}">${b[0]}</button>`).join('');
  $('#mask').classList.add('on');
  $$('#dlg-btn button').forEach(el=>el.onclick=()=>{const b=buttons[+el.dataset.ix];if(b[1]&&b[1]()===false)return;$('#mask').classList.remove('on')});
  setTimeout(()=>$('#dlg-btn button').focus(),0);
}
const msg=t=>dialog('알림',esc(t),[['확인']]);

/* 표(그리드): 줄 선택·방향키·두 번 누르기 */
function grid(host,cols,rows,o){
  o=o||{};host._cols=cols;host._rows=rows;host._o=o;
  host.innerHTML='<table><colgroup><col style="width:40px">'+cols.map(c=>`<col style="width:${c.w}px">`).join('')+'</colgroup><thead><tr><th>No</th>'+cols.map(c=>`<th>${esc(c.t)}</th>`).join('')+'</tr></thead><tbody>'+
    (rows.length?rows.map((r,ri)=>`<tr data-ri="${ri}" class="${o.rowCls?o.rowCls(r):''}${o.key&&host._sel===o.key(r)?' sel':''}"><td class="n">${o.noNum&&o.noNum(r)?'':ri+1+(o.start||0)}</td>`+cols.map(c=>{const v=c.v(r);return `<td class="${c.a||''}${c.cls&&c.cls(r)?' '+c.cls(r):''}" title="${esc(c.h?'':v)}">${c.h?c.h(r):esc(v)}</td>`}).join('')+'</tr>').join(''):
    `<tr><td class="empty" colspan="${cols.length+1}">${esc(o.empty||'자료가 없습니다.')}</td></tr>`)+'</tbody></table>';
  if(host._wired)return;host._wired=1;
  host.addEventListener('click',e=>{const tr=e.target.closest('tr[data-ri]');if(tr)pick(host,+tr.dataset.ri)});
  host.addEventListener('dblclick',e=>{const tr=e.target.closest('tr[data-ri]');if(tr&&host._o.dbl)host._o.dbl(host._rows[+tr.dataset.ri])});
  host.addEventListener('keydown',e=>{
    if(!['ArrowDown','ArrowUp','Enter'].includes(e.key))return;e.preventDefault();
    const c=host.querySelector('tr.sel');let ix=c?+c.dataset.ri:-1;
    if(e.key==='Enter'){if(ix>=0&&host._o.dbl)host._o.dbl(host._rows[ix]);return}
    ix=Math.max(0,Math.min(host._rows.length-1,ix+(e.key==='ArrowDown'?1:-1)));if(host._rows.length)pick(host,ix);
  });
}
function pick(host,ix){
  const r=host._rows[ix];if(!r||!host._o.sel)return;
  host.querySelectorAll('tr.sel').forEach(t=>t.classList.remove('sel'));
  const tr=host.querySelector(`tr[data-ri="${ix}"]`);if(tr){tr.classList.add('sel');tr.scrollIntoView({block:'nearest'})}
  if(host._o.key)host._sel=host._o.key(r);
  host._o.sel(r);
}
const fmRows=rows=>rows.map(r=>'<tr>'+r.map((c,ix)=>ix%2?`<td class="${c.a||''}">${c.h!=null?c.h:esc(c.v)}</td>`:`<th>${esc(c)}</th>`).join('')+'</tr>').join('');
const COLS4='<colgroup><col style="width:28%"><col style="width:22%"><col style="width:28%"><col style="width:22%"></colgroup>';

/* 탭 */
function go(p){
  cur=p;
  $$('#mdi button').forEach(b=>b.setAttribute('aria-selected',b.dataset.s===p));
  const todo=!!OLD[p];
  $('#s-home').classList.toggle('on',p==='home');$('#s-items').classList.toggle('on',p==='items');$('#s-todo').classList.toggle('on',todo);
  $('#detail').classList.toggle('off',p!=='items');
  if(todo){const [n,u]=OLD[p];
    $('#todo-body').innerHTML=`<b>${esc(n)}</b> 화면은 아직 이 화면으로 옮기지 않았습니다.<br>지금은 기존 화면에서 같은 기능을 쓸 수 있습니다.<br><button class="b" id="todo-go">기존 ${esc(n)} 화면 열기</button>`;
    $('#todo-go').onclick=()=>{location.href=u}}
  else draw();
  sbmsg('준비');
}
const draw=()=>({home:drawHome,items:drawItems})[cur]();

/* 점검현황 */
async function drawHome(){
  try{
    const [d,run]=await Promise.all([api('/api/dashboard'),api('/api/checks/runs/latest').catch(()=>null)]);
    RULES=d.rules;OPEN=d.problemCount;drawStatus();
    const c=d.cards, std=VERS.find(v=>v.current), urgent=d.rules.filter(r=>r.countsInDashboard).reduce((s,r)=>s+r.urgentOpen,0);
    const red=n=>({h:`<span class="${n>0?'red':''}">${fmt(n)}</span>`,a:'r'});
    $('#h-basic').innerHTML=COLS4+fmRows([
      ['원내코드 수',{v:fmt(c.itemCount),a:'r'},'공식 코드 연결',{v:fmt(c.linkedCount),a:'r'}],
      ['연결률',{v:c.itemCount?(c.linkedCount*100/c.itemCount).toFixed(1)+'%':'-',a:'r'},'연결 안 됨·확인 필요',{v:fmt(c.itemCount-c.linkedCount),a:'r'}],
      ['승인 대기',{v:fmt(c.pendingProposals),a:'r'},'공고 전 상태 변경',red(c.beforeNoticeCount)],
      ['미처리 검토 대상',red(d.problemCount),'그 중 우선 검토',red(urgent)]
    ]);
    $('#h-upd').innerHTML=COLS4+fmRows([
      ['현재판',{v:std?std.baseDate:'-',a:'c'},'전체 행수',{v:std?fmt(std.rowCount):'-',a:'r'}],
      ['재점검 시각',{v:run?run.startedAt.slice(0,16).replace('T',' '):'-',a:'c'},'재점검 기준판',{v:run?run.baseDate:'-',a:'c'}],
      ['신규',{v:run?fmt(run.newCnt):'-',a:'r'},'해소',{v:run?fmt(run.resolvedCnt):'-',a:'r'}],
      ['유지',{v:run?fmt(run.keepCnt):'-',a:'r'},'재발',{v:run?fmt(run.reopenCnt):'-',a:'r'}]
    ]);
    const cnt=d.rules.filter(r=>r.countsInDashboard);
    const T={ruleId:'',name:'합계',total:cnt.reduce((s,r)=>s+r.total,0),openCount:cnt.reduce((s,r)=>s+r.openCount,0),urgentOpen:urgent,tot:1};
    const pct=r=>r.total?Math.round((r.total-r.openCount)*1000/r.total)/10+'%':'-';
    grid($('#g-home'),[
      {t:'코드',w:90,a:'c',v:r=>r.ruleId},{t:'점검항목',w:420,v:r=>r.name+(r.countByGroup?' (그룹 수)':'')},
      {t:'대상',w:90,a:'r',v:r=>fmt(r.total)},{t:'미처리',w:90,a:'r',v:r=>fmt(r.openCount),cls:r=>r.openCount?'red':''},
      {t:'우선검토',w:90,a:'r',v:r=>fmt(r.urgentOpen),cls:r=>r.urgentOpen?'red':''},
      {t:'처리 끝남',w:90,a:'r',v:r=>fmt(r.total-r.openCount)},{t:'처리율',w:90,a:'r',v:pct}
    ],[...d.rules,T],{rowCls:r=>r.tot?'tot':(r.countsInDashboard===false?'ref':''),noNum:r=>r.tot,
      dbl:r=>{if(r.ruleId){$('#i-chk').value=r.ruleId;go('items')}}});
    fillRuleOptions();
  }catch(e){msg(e.message)}
}
function fillRuleOptions(){
  const s=$('#i-chk');if(s.options.length>3)return;
  s.insertAdjacentHTML('beforeend',RULES.map(r=>`<option value="${r.ruleId}">${r.ruleId} ${esc(r.name)}</option>`).join(''));
}

/* 약품마스터 조회 */
const params=()=>{const p=new URLSearchParams();
  [['q','#i-q'],['check','#i-chk'],['linkMethod','#i-link'],['bidGroup','#i-g']].forEach(([k,id])=>{const v=$(id).value.trim();if(v)p.set(k,v)});
  if($('#i-tj').value==='Y')p.set('exitPrevent','true');return p};
async function drawItems(){
  fillRuleOptions();
  try{
    const p=params();p.set('page',PAGE);
    const d=await api('/api/items?'+p);
    PAGE=d.page;PAGES=Math.max(1,Math.ceil(d.total/d.size));
    $('#i-cnt').textContent=fmt(d.total);$('#i-page').textContent=PAGE+' / '+PAGES;
    $('#i-prev').disabled=PAGE<=1;$('#i-next').disabled=PAGE>=PAGES;
    grid($('#g-items'),[
      {t:'원내코드',w:100,v:r=>r.hospCode},{t:'성분명·제품명',w:280,v:r=>r.ingredient},{t:'규격',w:120,v:r=>r.spec},
      {t:'입찰그룹',w:100,v:r=>r.bidGroup},{t:'퇴장',w:44,a:'c',v:r=>r.exitPrevent?'Y':''},{t:'보험코드',w:96,a:'c',v:r=>r.insCode},
      {t:'공식 제품명',w:260,v:r=>r.productName||''},{t:'연결방식',w:110,v:r=>linkLabel(r.linkMethod)},
      {t:'검토 대상 규칙',w:190,v:r=>(r.checks||'').replace(/,/g,', '),cls:()=>'red'}
    ],d.rows,{key:r=>r.itemId,start:(PAGE-1)*d.size,sel:r=>openDetail(r.itemId),empty:'조건에 맞는 약품이 없습니다.'});
    $('#g-items')._sel=null;DET.id=null;renderDetail();
  }catch(e){msg(e.message)}
}
['i-link','i-chk','i-tj'].forEach(id=>$('#'+id).addEventListener('change',()=>{PAGE=1;drawItems()}));
['i-q','i-g'].forEach(id=>$('#'+id).addEventListener('keydown',e=>{if(e.key==='Enter'){PAGE=1;drawItems()}}));
$('#i-prev').onclick=()=>{if(PAGE>1){PAGE--;drawItems()}};
$('#i-next').onclick=()=>{if(PAGE<PAGES){PAGE++;drawItems()}};

/* 하단 상세: 약품 정보 + 공식 코드·점검·공고 이력·연결 */
const DET={id:null,data:null,tab:'std'};
async function openDetail(id){
  DET.id=id;
  try{DET.data=await api('/api/items/'+id)}catch(e){DET.data=null;msg(e.message)}
  renderDetail();
}
const TABS=[['std','공식 코드'],['chk','점검'],['notice','공고 이력'],['link','연결']];
function renderDetail(){
  const d=DET.data;
  $('#d-tabs').innerHTML=TABS.map(([k,t])=>`<button role="tab" data-k="${k}" aria-selected="${DET.tab===k}">${t}</button>`).join('');
  $$('#d-tabs button').forEach(b=>b.onclick=()=>{DET.tab=b.dataset.k;renderDetail()});
  if(!d||DET.id==null){
    $('#d-ver').textContent='';
    $('#d-form').innerHTML='<tr><td style="text-align:center;color:#6B7B8F;height:60px">목록에서 약품을 고르면 정보가 나옵니다.</td></tr>';
    $('#d-body').innerHTML='';return;
  }
  const i=d.item;
  $('#d-ver').textContent=d.baseDate+' 판 기준';
  $('#d-form').innerHTML=COLS4+fmRows([
    ['원내코드',{v:i.hospCode,a:'c'},'입찰그룹',{v:i.bidGroup||'',a:'c'}],
    ['성분명·제품명',{v:i.ingredient},'규격',{v:i.spec||''}],
    ['현재 보험코드',{v:i.insCode||'',a:'c'},'공고 보험코드',{v:i.hospInsCode||'',a:'c'}],
    ['제형',{v:i.form||'',a:'c'},'업체',{v:i.company||''}],
    ['퇴장방지',{v:i.exitPrevent?'Y':'N',a:'c'},'공고 등장 횟수',{v:fmt(i.appearCount),a:'r'}],
    ['최초 공고',{v:(i.firstNoticeNo||'')+' '+(i.firstNoticeDate||''),a:'c'},'후보 보험코드',{v:(i.candCodes||'').replace(/,/g,', ')}]
  ]);
  const tbl=(cols,rows,empty)=>rows&&rows.length?`<div class="grid" style="flex:1"><table><thead><tr>${cols.map(c=>`<th>${c[0]}</th>`).join('')}</tr></thead><tbody>${rows.map(r=>'<tr>'+cols.map(c=>`<td class="${c[2]||''}">${esc(c[1](r))}</td>`).join('')+'</tr>').join('')}</tbody></table></div>`:`<div style="color:#6B7B8F;padding:12px">${empty}</div>`;
  const B={
    std:()=>tbl([['표준코드',r=>r.stdCode,'c'],['제품명',r=>r.productName],['업체',r=>r.company],['규격',r=>r.spec],['취소일',r=>r.cancelDate||'','c'],['양도양수 종료',r=>r.transferEndDate||'','c']],d.std,'연결된 공식 코드가 없습니다.'),
    chk:()=>tbl([['규칙',r=>r.ruleId,'c'],['점검항목',r=>r.ruleName],['처리 상태',r=>({OPEN:'미처리',DONE:'조치완료',EXCEPTION:'정상(예외)'}[r.status]||r.status),'c'],['우선',r=>r.priorityFlag==='URGENT'?'우선 검토':'','c']],d.checks,'이 약품에 걸린 검토 대상이 없습니다.'),
    notice:()=>tbl([['공고번호',r=>r.noticeNo,'c'],['공고일',r=>r.postedDate,'c'],['구분',r=>r.kind,'c'],['행',r=>r.rowNo,'r'],['공고 보험코드',r=>r.insCodeRaw||'','c'],['업체',r=>r.company||'']],d.notices,'공고 이력이 없습니다.'),
    link:()=>{const l=d.currentLink,p=d.pastLinks||[];
      return tbl([['구분',r=>r.k,'c'],['연결 방식',r=>linkLabel(r.linkMethod)],['보험코드',r=>r.insCode||'','c'],['기준판',r=>r.baseDate||'','c'],['만든 시각',r=>(r.createdAt||'').slice(0,16).replace('T',' '),'c']],
        [...(l?[Object.assign({k:'현재'},l)]:[]),...p.map(x=>Object.assign({k:'이전'},x))],'연결 기록이 없습니다.')}
  };
  $('#d-body').innerHTML=B[DET.tab]();
}

/* 위·아래 띠 */
function drawStatus(){
  const std=VERS.find(v=>v.current);
  $('#sb-user').textContent='사용자 : '+(ME?ME.name:'-');
  $('#sb-ver').textContent='기준판 : '+(std?std.baseDate:'-');
  $('#sb-open').innerHTML='미처리 : <span class="red">'+fmt(OPEN)+'</span> 건';
}
function clock(){const n=new Date(),p=x=>String(x).padStart(2,'0');
  $('#sb-clock').textContent=`${n.getFullYear()}-${p(n.getMonth()+1)}-${p(n.getDate())} ${p(n.getHours())}:${p(n.getMinutes())}`;
  $('#t-date').textContent=`${n.getFullYear()}. ${p(n.getMonth()+1)}. ${p(n.getDate())}.`}
setInterval(clock,30000);clock();

/* 도구줄 */
$('#tb-find').onclick=()=>{PAGE=1;draw();sbmsg('조회되었습니다.')};
$('#tb-reset').onclick=()=>{
  if(cur==='items'){['#i-q','#i-g','#i-link','#i-chk','#i-tj'].forEach(id=>{$(id).value=''});PAGE=1;drawItems();sbmsg('조건을 처음 상태로 돌렸습니다.')}
  else sbmsg('이 화면에는 지울 조건이 없습니다.');
};
$('#tb-xls').onclick=()=>{
  if(cur!=='items'){msg('약품마스터 조회 화면에서 쓸 수 있습니다.');return}
  location.href='/export/items.csv?'+params();sbmsg('지금 조건 그대로 CSV를 내려받습니다.');
};
$('#tb-out').onclick=()=>{
  const f=document.createElement('form');f.method='post';f.action='/logout';
  f.innerHTML=`<input type="hidden" name="${esc(ME.csrfParam)}" value="${esc(ME.csrfToken)}">`;document.body.appendChild(f);f.submit();
};
document.addEventListener('keydown',e=>{if(e.key==='F3'){e.preventDefault();$('#tb-find').click()}else if(e.key==='Escape'){$('#mask').classList.remove('on')}});
$$('#mdi button').forEach(b=>b.onclick=()=>go(b.dataset.s));

/* 시작 */
(async function(){
  try{
    [ME,VERS]=await Promise.all([api('/app/me'),api('/api/std/versions')]);
    const role={ADMIN:'관리자',APPROVER:'승인자',STAFF:'담당자'}[ME.roles[0]]||'';
    $('#t-user').textContent=ME.name+(role?' ('+role+')':'');
    $('#g-ver').innerHTML=VERS.map(v=>`<option${v.current?' selected':''}>${v.baseDate}${v.current?' (현재)':''}</option>`).join('')||'<option>판 없음</option>';
    $('#g-ver').disabled=true;$('#g-ver').title='표준코드 판 변경은 기존 기준판 관리 화면에서 합니다.';
    $('#i-link').insertAdjacentHTML('beforeend',Object.entries(LINK).map(([k,t])=>`<option value="${k}">${t}</option>`).join('')+'<option value="UNLINKED">연결 전</option>');
    drawStatus();
  }catch(e){msg(e.message)}
  go('home');
})();
})();
