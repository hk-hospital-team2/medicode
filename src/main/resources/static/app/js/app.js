/* 시안(ImJongSeo/ui)의 화면을 실제 서버 데이터에 연결한 것. 점검현황·약품마스터 조회는 서버 API, 나머지 탭은 기존 화면으로 안내한다. */
(function(){
"use strict";
const $=s=>document.querySelector(s), $$=s=>[...document.querySelectorAll(s)];
const esc=s=>String(s==null?'':s).replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
const fmt=n=>(+n||0).toLocaleString('ko-KR');
const sbmsg=t=>{$('#sb-msg').textContent=t};
const LINK={PRODUCT:'① 제품코드',REP:'②-1 대표코드',PACK_OK:'②-2 포장코드',PACK_CHECK:'②-2 확인 필요',NONE:'③ 연결 없음',MANUAL:'승인으로 바꿈'};
const linkLabel=m=>m?(LINK[m]||m):'연결 전';
const ST={OPEN:'미처리',DONE:'조치완료',EXCEPT:'정상(예외)'};
const RUN={NEW:'신규',KEEP:'유지',REOPEN:'재발',RESOLVED:'해소'};
const KV={code:'보험코드',transferEndDate:'양도양수 종료일',noticeNo:'공고번호',noticeDate:'공고일',oldCompany:'이전 업체',successor:'후속 코드',successorCount:'후속 코드 수',newCode:'새 코드',otherCandidates:'다른 후보'};
let CAN_PROPOSE=false,ME=null,VERS=[],RULES=[],OPEN=0,PAGE=1,PAGES=1,LPAGE=1,LPAGES=1,cur='home';

/* 서버 호출: 로그인이 풀렸으면 로그인 화면으로 */
async function api(url,opt){
  const r=await fetch(url,Object.assign({credentials:'same-origin',headers:{'Accept':'application/json'}},opt));
  if(r.redirected&&/\/login/.test(r.url)||r.status===401){location.href='/login';throw new Error('로그인이 필요합니다.')}
  if(!r.ok){let m='',b=null;try{b=await r.json();m=b.message}catch(e){}const er=new Error(m||(r.status===403?'이 작업을 할 권한이 없습니다.':'요청에 실패했습니다('+r.status+').'));er.body=b;throw er}
  const t=await r.text();return t?JSON.parse(t):null;
}

/* 대화상자 */
function dialog(title,html,buttons){
  $('#dlg-t').textContent=title;$('#dlg-b').innerHTML=html;
  $('#dlg-btn').innerHTML=buttons.map((b,ix)=>`<button class="b" data-ix="${ix}">${b[0]}</button>`).join('');
  $('#mask').classList.add('on');
  $$('#dlg-btn button').forEach(el=>el.onclick=()=>{const b=buttons[+el.dataset.ix];if(b[1]&&b[1]()===false)return;$('#mask').classList.remove('on')});
  setTimeout(()=>$('#dlg-btn button').focus(),0);
}
const msg=(t,after)=>dialog('알림',esc(t),[['확인',after]]);
const send=(url,method,body)=>api(url,{method,headers:Object.assign({'Accept':'application/json',[ME.csrfHeader]:ME.csrfToken},body instanceof FormData?{}:{'Content-Type':'application/json'}),body:body instanceof FormData?body:JSON.stringify(body)});
const dt=v=>String(v||'').slice(0,16).replace('T',' ');   // 2026-12-07T16:25:15 -> 2026-12-07 16:25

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
const tabBar=(tabs,onPick)=>{
  $('#d-tabs').innerHTML=tabs.map(([k,t])=>`<button role="tab" data-k="${k}" aria-selected="${DET.tab===k}">${t}</button>`).join('');
  $$('#d-tabs button').forEach(b=>b.onclick=()=>{DET.tab=b.dataset.k;onPick()});
};
function clearDetail(host){$(host)._sel=null;DET.id=null;DET.data=null;DET.res=null;renderDetail()}
const fmRows=rows=>rows.map(r=>'<tr>'+r.map((c,ix)=>ix%2?`<td class="${c.a||''}">${c.h!=null?c.h:esc(c.v)}</td>`:`<th>${esc(c)}</th>`).join('')+'</tr>').join('');
const cols4=w=>`<colgroup><col style="width:${w}px"><col><col style="width:${w}px"><col></colgroup>`;   // 라벨 칸만 고정 폭, 값 칸은 나머지를 똑같이 나눠 가진다
const COLS4=cols4(150);

/* 탭 */
const DETAIL_SCR=['items','review','prop'];
function go(p){
  cur=p;
  $$('#mdi button').forEach(b=>b.setAttribute('aria-selected',b.dataset.s===p));
  $$('.scr').forEach(x=>x.classList.toggle('on',x.id==='s-'+p));
  $('#detail').classList.toggle('off',!DETAIL_SCR.includes(p));
  DET.mode=p;DET.id=null;DET.data=null;DET.res=null;DET.tab=p==='review'?'handle':p==='prop'?'check':'std';
  draw();sbmsg('준비');
}
const draw=()=>({home:drawHome,items:drawItems,review:drawReview,prop:drawProp,bids:drawBids,impact:drawImpact,log:drawLog,base:drawBase,set:drawSet,acc:drawAcc})[cur]();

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
      ['재점검 시각',{v:run?dt(run.startedAt):'-',a:'c'},'재점검 기준판',{v:run?run.baseDate:'-',a:'c'}],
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
const ruleOptions=()=>RULES.map(r=>`<option value="${r.ruleId}">${r.ruleId} ${esc(r.name)}</option>`).join('');
function fillRuleOptions(){
  const s=$('#i-chk');if(s.options.length>3)return;
  s.insertAdjacentHTML('beforeend',ruleOptions());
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
    clearDetail('#g-items');
  }catch(e){msg(e.message)}
}
['i-link','i-chk','i-tj'].forEach(id=>$('#'+id).addEventListener('change',()=>{PAGE=1;drawItems()}));
['i-q','i-g'].forEach(id=>$('#'+id).addEventListener('keydown',e=>{if(e.key==='Enter'){PAGE=1;drawItems()}}));
$('#i-prev').onclick=()=>{if(PAGE>1){PAGE--;drawItems()}};
$('#i-next').onclick=()=>{if(PAGE<PAGES){PAGE++;drawItems()}};

/* 하단 상세: 약품 정보 + 탭(약품마스터: 공식 코드·점검·공고·연결 / 점검대상: 처리·근거·공식 코드·공고) */
const DET={mode:'items',id:null,data:null,res:null,tab:'std'};
async function openDetail(itemId,res){
  DET.id=itemId;DET.res=res||null;
  let d=null;try{d=await api('/api/items/'+itemId)}catch(e){if(DET.id===itemId)msg(e.message)}
  if(DET.id!==itemId)return;   // 그 사이 다른 줄을 눌렀다
  DET.data=d;renderDetail();
}
const TABS_ITEMS=[['std','공식 코드'],['chk','점검'],['notice','공고 이력'],['link','연결'],['propose','연결 변경 제안']];
const TABS_REVIEW=[['handle','처리'],['why','점검 근거'],['std','공식 코드'],['notice','공고 이력'],['propose','연결 변경 제안']];
const TABS_PROP=[['check','승인 전 확인'],['new','새 코드 공식 행'],['old','지금 코드 공식 행']];
const tbl=(cols,rows,empty)=>rows&&rows.length?`<div class="grid" style="flex:1"><table><thead><tr>${cols.map(c=>`<th>${c[0]}</th>`).join('')}</tr></thead><tbody>${rows.map(r=>'<tr>'+cols.map(c=>`<td class="${c[2]||''}">${esc(c[1](r))}</td>`).join('')+'</tr>').join('')}</tbody></table></div>`:`<div style="color:#6B7B8F;padding:12px">${empty}</div>`;
const kvTable=o=>{const rows=Object.entries(o||{}).filter(([k,v])=>v!==null&&v!==''&&!(Array.isArray(v)&&!v.length));
  return rows.length?`<table class="fm">${rows.map(([k,v])=>`<tr><th style="width:36%">${esc(KV[k]||k)}</th><td>${esc(typeof v==='object'?JSON.stringify(v):v)}</td></tr>`).join('')}</table>`:'<div style="color:#6B7B8F;padding:12px">표시할 근거가 없습니다.</div>'};
function renderDetail(){
  if(DET.mode==='prop')return renderProp();
  const d=DET.data,tabs=(DET.mode==='review'?TABS_REVIEW:TABS_ITEMS).filter(t=>t[0]!=='propose'||CAN_PROPOSE);
  tabBar(tabs,renderDetail);
  if(!d||DET.id==null){
    $('#d-ver').textContent='';
    $('#d-form').innerHTML='<tr><td style="text-align:center;color:#6B7B8F;height:60px">목록에서 줄을 고르면 정보가 나옵니다.</td></tr>';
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
  const B={
    std:()=>tbl([['표준코드',r=>r.stdCode,'c'],['제품명',r=>r.productName],['업체',r=>r.company],['규격',r=>r.spec],['취소일',r=>r.cancelDate||'','c'],['양도양수 종료',r=>r.transferEndDate||'','c']],d.std,'연결된 공식 코드가 없습니다.'),
    chk:()=>tbl([['규칙',r=>r.ruleId,'c'],['점검항목',r=>r.ruleName],['처리 상태',r=>ST[r.status]||r.status,'c'],['우선',r=>r.priorityFlag==='URGENT'?'우선 검토':'','c']],d.checks,'이 약품에 걸린 검토 대상이 없습니다.'),
    notice:()=>tbl([['공고번호',r=>r.noticeNo,'c'],['공고일',r=>r.postedDate,'c'],['구분',r=>r.kind,'c'],['행',r=>r.rowNo,'r'],['공고 보험코드',r=>r.insCodeRaw||'','c'],['업체',r=>r.company||'']],d.notices,'공고 이력이 없습니다.'),
    link:()=>{const l=d.currentLink,p=d.pastLinks||[];
      return tbl([['구분',r=>r.k,'c'],['연결 방식',r=>linkLabel(r.linkMethod)],['보험코드',r=>r.insCode||'','c'],['기준판',r=>r.baseDate||'','c'],['만든 시각',r=>dt(r.createdAt),'c']],
        [...(l?[Object.assign({k:'현재'},l)]:[]),...p.map(x=>Object.assign({k:'이전'},x))],'연결 기록이 없습니다.')},
    propose:()=>proposeBox(),
    why:()=>DET.res?kvTable(DET.res.detail):'',
    handle:()=>{const r=DET.res&&DET.res.row;if(!r)return '';
      const done=r.status!=='OPEN';
      return `<table class="fm"><tr><th style="width:28%">점검항목</th><td>${esc(r.ruleId)} · 단계 ${esc(RUN[r.runState]||r.runState)}${r.priorityFlag==='URGENT'?' · <span class="red">우선 검토</span>':''}</td></tr>
        <tr><th>처리 상태</th><td>${esc(ST[r.status]||r.status)}${done?' · '+esc(r.handledByName||'')+' '+esc(dt(r.handledAt)):''}</td></tr>
        ${done?`<tr><th>근거 메모</th><td>${esc(r.note||'')}</td></tr>`:
        `<tr><th>처리</th><td class="ed"><select id="h-st"><option value="DONE">조치완료</option><option value="EXCEPT">정상(예외)</option></select></td></tr>
         <tr><th>근거 메모</th><td class="ed"><input id="h-note" type="text" maxlength="500" style="width:100%" placeholder="근거를 꼭 적어 주세요."></td></tr>`}</table>
        ${done?'':'<div class="btns" style="margin-top:6px"><button class="b" id="h-save">처리 저장</button></div>'}`}
  };
  $('#d-body').innerHTML=B[DET.tab]();
  const sv=$('#h-save');if(sv)sv.onclick=saveHandle;
  if(DET.tab==='propose')wirePropose();
}
async function saveHandle(){
  const r=DET.res.row,note=$('#h-note').value.trim();
  if(!note){msg('근거 메모를 적어 주세요.');return}
  try{await send('/api/checks/'+r.resultId,'PUT',{status:$('#h-st').value,note});
    msg('처리했습니다.',()=>drawReview());sbmsg('처리했습니다.')}catch(e){msg(e.message)}
}

/* 점검대상 관리 */
async function drawReview(){
  try{
    if(!RULES.length)RULES=(await api('/api/checks/summary')).map(r=>({ruleId:r.ruleId,name:r.name,countByGroup:r.countByGroup}));
    const sel=$('#r-rule');if(!sel.options.length)sel.innerHTML=ruleOptions();
    const p=new URLSearchParams({rule:sel.value});
    if($('#r-st').value){p.set('status',$('#r-st').value);p.set('all','true')}
    if($('#r-urg').value)p.set('urgent','true');
    let rows=await api('/api/checks?'+p);
    const q=$('#r-q').value.trim().toLowerCase();
    if(q)rows=rows.filter(x=>(x.row.hospCode+' '+x.row.ingredient).toLowerCase().includes(q));
    $('#r-cnt').textContent=fmt(rows.length);
    grid($('#g-review'),[
      {t:'원내코드',w:100,v:x=>x.row.hospCode},{t:'성분명·제품명',w:280,v:x=>x.row.ingredient},{t:'규격',w:110,v:x=>x.row.spec||''},
      {t:'입찰그룹',w:90,v:x=>x.row.bidGroup||''},{t:'우선',w:70,a:'c',v:x=>x.row.priorityFlag==='URGENT'?'우선검토':'',cls:x=>x.row.priorityFlag==='URGENT'?'red':''},
      {t:'처리상태',w:90,a:'c',v:x=>ST[x.row.status]||x.row.status,cls:x=>x.row.status==='OPEN'?'red':''},
      {t:'단계',w:60,a:'c',v:x=>RUN[x.row.runState]||x.row.runState},{t:'근거',w:300,v:x=>(x.row.causeValue||'').replace(/\|/g,' · ')}
    ],rows,{key:x=>x.row.resultId,sel:x=>openDetail(x.row.itemId,x),empty:'조건에 맞는 점검 대상이 없습니다.'});
    clearDetail('#g-review');
  }catch(e){msg(e.message)}
}
['r-rule','r-st','r-urg'].forEach(id=>$('#'+id).addEventListener('change',drawReview));
$('#r-q').addEventListener('keydown',e=>{if(e.key==='Enter')drawReview()});

/* 연결 변경 제안(담당자·관리자): 후보 보기 + 새 보험코드와 사유로 제안 */
function proposeBox(){
  return `<div style="display:flex;gap:6px;align-items:center">
      <span class="fi"><span class="lb">새 보험코드</span><input id="pr-code" maxlength="9" style="width:110px" placeholder="9자리 숫자"></span>
      <span class="fi" style="flex:1"><span class="lb">사유</span><input id="pr-why" type="text" maxlength="500" style="flex:1;min-width:0" placeholder="바꾸는 이유를 적어 주세요."></span>
      <button class="b" id="pr-go">제안</button></div>
    <div id="pr-cand" style="color:#6B7B8F">후보를 찾는 중…</div>`;
}
async function wirePropose(){
  const id=DET.id;
  $('#pr-go').onclick=async()=>{
    const code=$('#pr-code').value.trim(),reason=$('#pr-why').value.trim();
    if(!/^\d{9}$/.test(code)){msg('새 보험코드는 9자리 숫자입니다.');return}
    if(!reason){msg('사유를 적어 주세요.');return}
    try{const body={itemId:id,newInsCode:code,reason};if(DET.mode==='review'&&DET.res)body.sourceResultId=DET.res.row.resultId;
      const r=await send('/api/proposals','POST',body);msg('제안했습니다(제안 번호 '+r.id+'). 승인자가 승인함에서 결재합니다.');sbmsg('제안했습니다.')}catch(e){msg(e.message)}
  };
  try{
    const c=await api('/api/items/'+id+'/candidates');
    if(DET.id!==id||!$('#pr-cand'))return;
    $('#pr-cand').innerHTML=c.candidates&&c.candidates.length?`<div style="margin-bottom:3px">후보(점수 높은 순). 줄을 누르면 새 보험코드에 채워집니다. 찾은 성분명: ${esc((c.terms||[]).join(', '))}</div>`+
      `<div class="grid" style="height:160px"><table style="width:100%;table-layout:fixed"><colgroup><col style="width:100px"><col><col style="width:150px"><col style="width:60px"></colgroup><thead><tr><th>코드</th><th>제품명</th><th>업체</th><th>점수</th></tr></thead><tbody>${c.candidates.map(x=>`<tr data-code="${esc(x.code)}"><td class="c">${esc(x.code)}</td><td>${esc(x.productName)}</td><td>${esc(x.company)}</td><td class="r">${x.score}</td></tr>`).join('')}</tbody></table></div>`:'후보가 없습니다.';
    $$('#pr-cand tr[data-code]').forEach(tr=>tr.onclick=()=>{$('#pr-code').value=tr.dataset.code});
  }catch(e){if($('#pr-cand'))$('#pr-cand').textContent='이 품목은 후보 추천 대상이 아닙니다(이미 연결돼 있습니다). 새 보험코드를 직접 적어 제안하세요.'}
}

/* 승인함(승인자·관리자) */
const PST={PENDING:'승인 대기',APPROVED:'승인',REJECTED:'반려'};
async function drawProp(){
  try{
    const st=$('#p-st').value;
    let rows=await api('/api/proposals'+(st?'?status='+st:''));
    const q=$('#p-q').value.trim().toLowerCase();
    if(q)rows=rows.filter(x=>(x.hospCode+' '+x.ingredient).toLowerCase().includes(q));
    $('#p-cnt').textContent=fmt(rows.length);
    grid($('#g-prop'),[
      {t:'번호',w:60,a:'c',v:x=>x.proposalId},{t:'원내코드',w:100,v:x=>x.hospCode},{t:'성분명·제품명',w:260,v:x=>x.ingredient},
      {t:'이전 코드',w:90,a:'c',v:x=>x.oldInsCode||''},{t:'새 코드',w:90,a:'c',v:x=>x.newInsCode},{t:'상태',w:80,a:'c',v:x=>PST[x.status]||x.status,cls:x=>x.status==='PENDING'?'red':''},
      {t:'제안자',w:90,v:x=>x.proposedByName||x.proposedByLogin||''},{t:'제안 시각',w:140,a:'c',v:x=>dt(x.proposedAt)},{t:'사유',w:300,v:x=>x.reason||''}
    ],rows,{key:x=>x.proposalId,sel:x=>openProp(x.proposalId),empty:'해당하는 제안이 없습니다.'});
    clearDetail('#g-prop');
  }catch(e){msg(e.message)}
}
$('#p-st').addEventListener('change',drawProp);
$('#p-q').addEventListener('keydown',e=>{if(e.key==='Enter')drawProp()});
async function openProp(id){
  DET.id=id;
  let d=null;try{d=await api('/api/proposals/'+id)}catch(e){if(DET.id===id)msg(e.message)}
  if(DET.id!==id)return;
  DET.data=d;renderDetail();
}
function renderProp(){
  const d=DET.data;
  tabBar(TABS_PROP,renderDetail);
  if(!d||DET.id==null){
    $('#d-ver').textContent='';
    $('#d-form').innerHTML='<tr><td style="text-align:center;color:#6B7B8F;height:60px">목록에서 제안을 고르면 정보가 나옵니다.</td></tr>';
    $('#d-body').innerHTML='';return;
  }
  const p=d.proposal;
  $('#d-ver').textContent=d.precheck&&d.precheck.baseDate?d.precheck.baseDate+' 판 기준':'';
  $('#d-form').innerHTML=COLS4+fmRows([
    ['원내코드',{v:p.hospCode,a:'c'},'상태',{v:PST[p.status]||p.status,a:'c'}],
    ['성분명·제품명',{v:p.ingredient},'규격',{v:p.spec||''}],
    ['이전 코드',{v:p.oldInsCode||'',a:'c'},'새 코드',{v:p.newInsCode,a:'c'}],
    ['제안자',{v:p.proposedByName||p.proposedByLogin||''},'제안 시각',{v:dt(p.proposedAt),a:'c'}],
    ['결재자',{v:p.decidedByName||'-'},'결재 시각',{v:dt(p.decidedAt)||'-',a:'c'}],
    ['사유',{v:p.reason||''},'반려 사유',{v:p.rejectReason||'-'}]
  ]);
  const stdCols=[['표준코드',r=>r.stdCode,'c'],['제품명',r=>r.productName],['업체',r=>r.company],['규격',r=>r.spec],['취소일',r=>r.cancelDate||'','c'],['양도양수 종료',r=>r.transferEndDate||'','c']];
  const B={
    check:()=>{
      const pc=d.precheck;
      const t=pc&&pc.checks&&pc.checks.length?tbl([['확인 항목',c=>c.label],['결과',c=>c.passed?'통과':'실패','c'],['내용',c=>c.detail||'']],pc.checks,''):'<div style="color:#6B7B8F;padding:8px">승인 전 확인 기록이 없습니다.</div>';
      const can=p.status==='PENDING'&&!d.mine;
      return t+(p.status==='PENDING'&&d.mine?'<div style="color:#6B7B8F;padding:6px">본인이 낸 제안은 결재할 수 없습니다.</div>':'')+
        (can?'<div class="btns" style="margin-top:6px"><button class="b" id="pp-ok">승인</button><button class="b" id="pp-no">반려</button></div>':'');
    },
    new:()=>tbl(stdCols,d.newStd,'새 코드에 해당하는 공식 행이 없습니다.'),
    old:()=>tbl(stdCols,d.oldStd,'지금 코드에 해당하는 공식 행이 없습니다.')
  };
  $('#d-body').innerHTML=B[DET.tab]();
  const ok=$('#pp-ok'),no=$('#pp-no');
  if(ok)ok.onclick=()=>dialog('확인',esc('제안 '+p.proposalId+'번을 승인해 연결을 '+(p.oldInsCode||'없음')+' → '+p.newInsCode+' 로 바꿉니다. 계속할까요?'),[['예',async()=>{
    try{const r=await send('/api/proposals/'+p.proposalId+'/approve','POST');setTimeout(()=>msg('승인했습니다. '+(r.remainingRules&&r.remainingRules.length?'아직 남은 검토 대상: '+r.remainingRules.join(', '):'남은 검토 대상이 없습니다.'),()=>drawProp()),50)}
    catch(e){const pc=e.body&&e.body.precheck;setTimeout(()=>msg(e.message+(pc&&pc.checks?'\n'+pc.checks.filter(c=>!c.passed).map(c=>c.label+': '+(c.detail||'')).join('\n'):'')),50)}
  }],['아니오']]);
  if(no)no.onclick=()=>{
    dialog('반려',`<span class="fi"><span class="lb">반려 사유</span><input id="rj-why" class="req" style="width:260px" maxlength="500"></span>`,[['반려',()=>{
      const reason=$('#rj-why').value.trim();if(!reason){$('#rj-why').focus();return false}
      send('/api/proposals/'+p.proposalId+'/reject','POST',{reason}).then(()=>{setTimeout(()=>msg('반려했습니다.',()=>drawProp()),50)}).catch(e=>setTimeout(()=>msg(e.message),50));
    }],['취소']]);
  };
}

/* 입찰 공고 관리 */
const KIND={REGULAR:'정기 본공고',EXIT:'정기 퇴장방지',REBID:'재입찰',ADD:'추가 공고'};
async function drawBids(){
  try{
    const y=$('#bd-year').value;
    const all=await api('/api/bids');
    const years=[...new Set(all.map(n=>n.bidYear))].sort((a,b)=>b-a);
    const ys=$('#bd-year');ys.innerHTML='<option value="">전체</option>'+years.map(v=>`<option${String(v)===y?' selected':''}>${v}</option>`).join('');
    if(!$('#bd-my').value&&years.length)$('#bd-my').value=years[0];
    const rows=y?all.filter(n=>String(n.bidYear)===y):all;
    $('#bd-cnt').textContent=fmt(rows.length);
    grid($('#g-bids'),[
      {t:'공고번호',w:90,a:'c',v:n=>n.noticeNo},{t:'게시일',w:100,a:'c',v:n=>n.postedDate},{t:'종류',w:110,v:n=>KIND[n.kind]||n.kind},
      {t:'양식',w:80,a:'c',v:n=>n.formType==='REGULAR'?'정기':'수시'},{t:'해',w:60,a:'c',v:n=>n.bidYear},{t:'파일',w:260,v:n=>n.fileName||''},
      {t:'행수',w:70,a:'r',v:n=>fmt(n.rowCount)},{t:'오류',w:60,a:'r',v:n=>fmt(n.errorCount),cls:n=>n.errorCount?'red':''},
      {t:'올린 시각',w:140,a:'c',v:n=>dt(n.uploadedAt)},{t:'올린 사람',w:90,v:n=>n.uploadedBy||''}
    ],rows,{empty:'올린 공고가 없습니다.'});
  }catch(e){msg(e.message)}
}
$('#bd-year').addEventListener('change',drawBids);
$('#bd-up').onclick=async()=>{
  const f=$('#bd-file').files[0];if(!f){msg('올릴 파일(xlsx 또는 csv)을 골라 주세요.');return}
  const fd=new FormData();fd.append('file',f);
  [['noticeNo','#bd-no'],['postedDate','#bd-date'],['kind','#bd-kind']].forEach(([k,id])=>{const v=$(id).value.trim();if(v)fd.append(k,v)});
  sbmsg('올리는 중입니다…');
  try{
    const r=await send('/api/bids','POST',fd);
    $('#bd-resbox').style.display='';
    $('#bd-ressum').textContent=`${r.noticeNo} · ${KIND[r.kind]||r.kind} · 정상 ${fmt(r.rowCount)}행 · 오류 ${fmt(r.errorCount)}행`;
    $('#bd-reserr').innerHTML=r.errors&&r.errors.length?tbl([['행',e=>e.rowNo,'r'],['원내코드',e=>e.hospCode||'','c'],['원인',e=>e.reason]],r.errors,''):'<div style="color:#6B7B8F;padding:6px">오류 행이 없습니다.</div>';
    $('#bd-file').value='';$('#bd-no').value='';
    sbmsg('올렸습니다. 원내 품목에 반영하려면 병합을 누르세요.');drawBids();
  }catch(e){
    const re=e.body&&e.body.reasons&&e.body.reasons.length?'\n'+e.body.reasons.slice(0,10).join('\n'):'';
    $('#bd-resbox').style.display='none';msg(e.message+re);sbmsg('올리지 못했습니다.');
  }
};
$('#bd-merge').onclick=async()=>{
  const y=+$('#bd-my').value;if(!y){msg('병합할 해를 적어 주세요.');return}
  dialog('확인',esc(y+'년 공고를 병합해 원내 품목에 반영하고 자동 연결·점검을 돌립니다. 계속할까요?'),[['예',async()=>{
    sbmsg('병합하는 중입니다…');
    try{const r=await send('/api/bids/merge','POST',{year:y});
      setTimeout(()=>msg(`${r.year}년 병합을 마쳤습니다. 전체 ${fmt(r.total)}개 중 새로 ${fmt(r.inserted)}개, 고침 ${fmt(r.updated)}개.`),50);
      sbmsg('병합했습니다.');drawBids()}catch(e){setTimeout(()=>msg(e.message),50)}
  }],['아니오']]);
};

/* 판갱신 비교 */
async function drawImpact(){
  const opts=VERS.filter(v=>v.jobStatus==='COMPLETED').map(v=>`<option value="${v.versionId}">${v.baseDate}${v.current?' (현재)':''}</option>`).join('');
  const keepA=$('#m-a').value,keepB=$('#m-b').value,first=!$('#m-a').options.length;
  $('#m-a').innerHTML=opts;$('#m-b').innerHTML=opts;
  if(first){if($('#m-a').options.length>1)$('#m-a').selectedIndex=1}else{$('#m-a').value=keepA;$('#m-b').value=keepB}
  $('#m-note').textContent=$('#m-a').options.length<2?'비교하려면 표준코드 판이 둘 이상 필요합니다. 기준판 관리에서 다른 시점 CSV를 올려 주세요.':'';
  $('#m-go').disabled=$('#m-a').options.length<2;
  try{
    const list=await api('/api/std/compare');
    grid($('#g-impact'),[
      {t:'비교한 시각',w:140,a:'c',v:c=>dt(c.createdAt)},{t:'이전판',w:100,a:'c',v:c=>c.fromBaseDate},{t:'신규판',w:100,a:'c',v:c=>c.toBaseDate},
      {t:'추가',w:70,a:'r',v:c=>fmt(c.added)},{t:'삭제',w:70,a:'r',v:c=>fmt(c.removed)},{t:'취소',w:70,a:'r',v:c=>fmt(c.cancelled)},
      {t:'양도양수 종료',w:100,a:'r',v:c=>fmt(c.transferEnded)},{t:'업체명 변경',w:100,a:'r',v:c=>fmt(c.companyChanged)},
      {t:'바뀐 코드',w:90,a:'r',v:c=>fmt(c.changedTotal)},{t:'바뀐 비율',w:80,a:'r',v:c=>c.changedRatio+'%'},{t:'영향 받은 원내 품목',w:130,a:'r',v:c=>fmt(c.hospitalAffected)}
    ],list,{empty:'아직 비교한 기록이 없습니다.'});
    const c=list[0];
    $('#m-res').innerHTML=c?COLS4+fmRows([
      ['이전판',{v:c.fromBaseDate+' ('+fmt(c.fromRowCount)+'행)',a:'c'},'신규판',{v:c.toBaseDate+' ('+fmt(c.toRowCount)+'행)',a:'c'}],
      ['추가',{v:fmt(c.added),a:'r'},'삭제',{v:fmt(c.removed),a:'r'}],
      ['취소',{v:fmt(c.cancelled),a:'r'},'양도양수 종료',{v:fmt(c.transferEnded),a:'r'}],
      ['업체명 변경',{v:fmt(c.companyChanged),a:'r'},'영향 받은 원내 품목',{v:fmt(c.hospitalAffected),a:'r'}]
    ]):'<tr><td style="text-align:center;color:#6B7B8F;height:50px">비교 결과가 없습니다.</td></tr>';
  }catch(e){msg(e.message)}
}
$('#m-go').onclick=async()=>{
  const a=+$('#m-a').value,b=+$('#m-b').value;
  if(a===b){msg('서로 다른 두 판을 골라 주세요.');return}
  try{await send('/api/std/compare','POST',{fromId:a,toId:b});sbmsg('비교했습니다.');drawImpact()}catch(e){msg(e.message)}
};

/* 처리이력 조회 */
async function drawLog(){
  const job=$('#l-kind').value==='job';
  $$('[data-proc]').forEach(el=>el.style.display=job?'none':'');
  $('#l-title').textContent=job?'작업 기록':'처리 이력';
  try{
    if(job){
      const rows=await api('/api/jobs');$('#l-cnt').textContent=fmt(rows.length);$('#l-page').textContent='1';
      grid($('#g-log'),[
        {t:'시작',w:140,a:'c',v:r=>dt(r.startedAt)},{t:'종료',w:140,a:'c',v:r=>dt(r.finishedAt)},
        {t:'구분',w:110,v:r=>r.kind},{t:'내용',w:330,v:r=>r.detail||''},{t:'결과',w:60,a:'c',v:r=>r.ok?'성공':'실패',cls:r=>r.ok?'':'red'},
        {t:'요약',w:260,v:r=>r.summary||''},{t:'실행자',w:90,v:r=>r.actor||'자동'}],rows,{empty:'작업 기록이 없습니다.'});
    }else{
      const p=new URLSearchParams({page:LPAGE});
      [['user','#l-who'],['action','#l-act'],['from','#l-from'],['to','#l-to']].forEach(([k,id])=>{const v=$(id).value.trim();if(v)p.set(k,v)});
      const d=await api('/api/audit?'+p);LPAGE=d.page;LPAGES=Math.max(1,Math.ceil(d.total/d.size));
      $('#l-cnt').textContent=fmt(d.total);$('#l-page').textContent=LPAGE+' / '+LPAGES;
      $('#l-prev').disabled=LPAGE<=1;$('#l-next').disabled=LPAGE>=LPAGES;
      grid($('#g-log'),[
        {t:'일시',w:140,a:'c',v:r=>dt(r.occurredAt)},{t:'처리자',w:90,v:r=>r.actorLogin||''},{t:'역할',w:80,a:'c',v:r=>r.actorRole||''},
        {t:'작업',w:130,v:r=>r.action},{t:'대상',w:100,v:r=>r.targetType||''},{t:'대상 번호',w:110,v:r=>r.targetId||''},{t:'내용',w:360,v:r=>r.detail||''}
      ],d.rows,{start:(LPAGE-1)*d.size,empty:'처리 이력이 없습니다.'});
    }
  }catch(e){msg(e.message)}
}
['l-kind','l-from','l-to'].forEach(id=>$('#'+id).addEventListener('change',()=>{LPAGE=1;drawLog()}));
['l-who','l-act'].forEach(id=>$('#'+id).addEventListener('keydown',e=>{if(e.key==='Enter'){LPAGE=1;drawLog()}}));
$('#l-prev').onclick=()=>{if(LPAGE>1){LPAGE--;drawLog()}};
$('#l-next').onclick=()=>{if(LPAGE<LPAGES){LPAGE++;drawLog()}};

/* 기준판 관리 */
async function drawBase(){
  try{
    VERS=await api('/api/std/versions');drawStatus();
    grid($('#g-base'),[
      {t:'기준일',w:100,a:'c',v:v=>v.baseDate},{t:'파일',w:200,v:v=>v.fileName||''},{t:'행수',w:90,a:'r',v:v=>fmt(v.rowCount)},{t:'건너뜀',w:70,a:'r',v:v=>fmt(v.skippedCount)},
      {t:'현재판',w:70,a:'c',v:v=>v.current?'현재':'',cls:v=>v.current?'st-done':''},{t:'적재 시각',w:140,a:'c',v:v=>dt(v.loadedAt)},
      {t:'적재자',w:90,v:v=>v.loadedBy||''},{t:'상태',w:90,a:'c',v:v=>v.jobStatus||''},
      {t:'관리',w:110,a:'c',v:v=>'',h:v=>v.current||v.jobStatus!=='COMPLETED'?'':`<button class="b sm" data-cur="${v.versionId}">현재판으로</button>`}
    ],VERS,{empty:'적재된 표준코드 판이 없습니다.'});
  }catch(e){msg(e.message)}
}
$('#g-base').addEventListener('click',e=>{
  const b=e.target.closest('button[data-cur]');if(!b)return;
  const v=VERS.find(x=>String(x.versionId)===b.dataset.cur);
  dialog('확인',esc((v?v.baseDate:'')+' 판을 현재 판으로 바꿉니다. 원내 품목의 연결과 점검이 이 판 기준으로 다시 돌아 결과가 바뀝니다. 계속할까요?'),[['예',async()=>{
    try{await send('/api/std/versions/'+b.dataset.cur+'/current','POST');sbmsg('현재판을 바꿨습니다. 자동 연결과 재점검이 이어서 돌았습니다.');drawBase()}catch(err){setTimeout(()=>msg(err.message),50)}
  }],['아니오']]);
});
$('#b-up').onclick=async()=>{
  const f=$('#b-file').files[0];if(!f){msg('올릴 CSV 파일을 골라 주세요.');return}
  const fd=new FormData();fd.append('file',f);if($('#b-date').value)fd.append('baseDate',$('#b-date').value);
  try{const r=await send('/api/std/versions','POST',fd);msg(r.baseDate+' 판 적재를 시작했습니다. 31만 행이라 잠시 걸립니다. 조금 뒤 조회를 눌러 상태를 확인하세요.',()=>drawBase())}catch(e){msg(e.message)}
};

/* 설정·계정 */
async function drawSet(){
  try{
    const [st,mf,sum]=await Promise.all([api('/api/settings').catch(()=>[]),api('/api/mfds/status').catch(()=>null),api('/api/checks/summary')]);
    grid($('#g-set'),[
      {t:'항목',w:200,v:x=>x.def.label},{t:'값',w:110,a:'c',v:x=>x.value,h:x=>`<input type="number" data-k="${esc(x.def.key)}" value="${x.value}" min="${x.def.min}" max="${x.def.max}" style="width:80px;height:22px;text-align:right">`},
      {t:'단위',w:60,a:'c',v:x=>x.def.unit},{t:'허용 범위',w:110,a:'c',v:x=>x.def.min+' ~ '+x.def.max},{t:'기본값',w:70,a:'r',v:x=>x.def.defaultValue},
      {t:'바꾼 사람',w:100,v:x=>x.updatedBy||''},{t:'바꾼 시각',w:140,a:'c',v:x=>dt(x.updatedAt)},
      {t:'저장',w:80,a:'c',v:x=>'',h:x=>`<button class="b sm" data-save="${esc(x.def.key)}">저장</button>`}
    ],st,{empty:'설정을 볼 권한이 없습니다(관리자만).'});
    $('#g-mf').innerHTML=mf?cols4(210)+fmRows([
      ['수집',{v:mf.enabled?'켜짐':'꺼짐(인증 키 없음)',a:'c'},'수집 일정',{v:mf.schedule||'',a:'c'}],
      ['마지막 성공',{v:mf.lastSuccess?dt(mf.lastSuccess.fetchedAt||mf.lastSuccess):'없음',a:'c'},'마지막 시도',{v:mf.lastFetch?dt(mf.lastFetch.fetchedAt||mf.lastFetch):'없음',a:'c'}],
      ['공급중단 공지',{v:fmt(mf.supplyCount),a:'r'},'회수·판매중지 공지',{v:fmt(mf.recallCount),a:'r'}],
      ['걸린 원내 품목(공급중단)',{v:fmt(mf.supplyItems),a:'r'},'걸린 원내 품목(회수)',{v:fmt(mf.recallItems),a:'r'}]
    ]):'<tr><td>식약처 수집 상태를 불러오지 못했습니다.</td></tr>';
    grid($('#g-rules'),[{t:'코드',w:90,a:'c',v:r=>r.ruleId},{t:'점검항목',w:420,v:r=>r.name},{t:'중요도',w:70,a:'c',v:r=>({M:'필수',S:'권장'}[r.priority]||r.priority)},{t:'세는 단위',w:90,a:'c',v:r=>r.countByGroup?'그룹':'품목'},{t:'지금 대상',w:90,a:'r',v:r=>fmt(r.active)}],sum,{});
  }catch(e){msg(e.message)}
}
$('#g-set').addEventListener('click',async e=>{
  const b=e.target.closest('button[data-save]');if(!b)return;
  const inp=$('#g-set input[data-k="'+b.dataset.save+'"]');
  try{await send('/api/settings','PUT',{key:b.dataset.save,value:String(inp.value)});sbmsg('설정을 저장했습니다.');drawSet()}catch(err){msg(err.message)}
});
$('#mf-go').onclick=async()=>{
  sbmsg('식약처 공지를 수집하는 중입니다…');
  try{const r=await send('/api/mfds/collect','POST');msg('수집했습니다. 공급중단 '+fmt(r.supplyTotal)+'건, 회수 '+fmt(r.recallTotal)+'건, 걸린 원내 품목 '+fmt(r.matchedItems)+'개.',()=>drawSet())}catch(e){msg(e.message)}
};

/* 점검 정확도 */
async function drawAcc(){
  $('#acc-sum').textContent='측정 중입니다. 가상 품목으로 점검을 직접 돌려 재므로 15초쯤 걸립니다…';sbmsg('점검 정확도를 측정하는 중입니다…');
  try{
    const d=await api('/api/checks/accuracy');
    $('#acc-sum').textContent=`기준판 ${d.version.baseDate} · 측정 ${dt(d.measuredAt)}`;sbmsg('측정을 마쳤습니다.');
    const pc=(a,b)=>a+b?Math.round(a*1000/(a+b))/10+'%':'-';
    grid($('#g-accr'),[{t:'규칙',w:90,a:'c',v:r=>r.ruleId},{t:'정탐',w:80,a:'r',v:r=>r.tp},{t:'오탐',w:80,a:'r',v:r=>r.fp,cls:r=>r.fp?'red':''},{t:'놓침',w:80,a:'r',v:r=>r.fn,cls:r=>r.fn?'red':''},{t:'정상',w:80,a:'r',v:r=>r.tn},
      {t:'정밀도',w:90,a:'r',v:r=>pc(r.tp,r.fp)},{t:'재현율',w:90,a:'r',v:r=>pc(r.tp,r.fn)}],d.rules,{});
    grid($('#g-acci'),[{t:'코드',w:100,v:r=>r.scenario.code},{t:'가상 품목',w:380,v:r=>r.scenario.title},{t:'기대',w:140,v:r=>r.scenario.expected.join(', ')},
      {t:'검출',w:140,v:r=>r.detected.join(', ')},{t:'놓침',w:110,v:r=>r.missed.join(', '),cls:()=>'red'},{t:'잘못 걸림',w:110,v:r=>r.extra.join(', '),cls:()=>'red'}],d.items,{});
  }catch(e){msg(e.message)}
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
    $('#t-hosp').textContent=ME.hospital||'';
    $('#t-user').textContent=ME.name+(role?' ('+role+')':'');
    $('#g-ver').innerHTML=VERS.map(v=>`<option${v.current?' selected':''}>${v.baseDate}${v.current?' (현재)':''}</option>`).join('')||'<option>판 없음</option>';
    $('#g-ver').disabled=true;$('#g-ver').title='표준코드 판 변경은 기존 기준판 관리 화면에서 합니다.';
    $('#i-link').insertAdjacentHTML('beforeend',Object.entries(LINK).map(([k,t])=>`<option value="${k}">${t}</option>`).join('')+'<option value="UNLINKED">연결 전</option>');
    CAN_PROPOSE=ME.roles.some(r=>r==='STAFF'||r==='ADMIN');
    if(!CAN_PROPOSE){$('[data-s=bids]').style.display='none';$('#lk-years').style.display='none'}
    if(!ME.roles.some(r=>r==='APPROVER'||r==='ADMIN'))$('[data-s=prop]').style.display='none';
    drawStatus();
  }catch(e){msg(e.message)}
  go('home');
})();
})();
