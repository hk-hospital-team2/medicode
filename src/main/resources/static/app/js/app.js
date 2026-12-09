/* 시안(ImJongSeo/ui)의 화면을 실제 서버 데이터에 연결한 것. 점검현황·약품마스터 조회는 서버 API, 나머지 탭은 기존 화면으로 안내한다. */
(function(){
"use strict";
const $=s=>document.querySelector(s), $$=s=>[...document.querySelectorAll(s)];
const esc=s=>String(s==null?'':s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const fmt=n=>(+n||0).toLocaleString('ko-KR');
const sbmsg=t=>{$('#sb-msg').textContent=t};
// 점검항목 이름 끝의 설명 괄호('(9자리 숫자 아님)' 등)는 화면에서 뺀다. 목록이 짧아지고 이름만 보고 고른다(12-08)
const rname=n=>String(n==null?'':n).replace(/\s*\([^()]*\)\s*$/,'');
const LINK={PRODUCT:'① 제품코드',REP:'②-1 대표코드',PACK_OK:'②-2 포장코드',PACK_CHECK:'②-2 확인 필요',NONE:'③ 연결 없음',MANUAL:'승인으로 바꿈'};
const linkLabel=m=>m?(LINK[m]||m):'연결 전';
const ST={OPEN:'미처리',DONE:'조치완료',EXCEPT:'정상(예외)'};
const RUN={NEW:'신규',KEEP:'유지',REOPEN:'재발',RESOLVED:'해소'};
const KV={code:'보험코드',cancelDate:'취소일',productName:'제품명',company:'업체',transferEndDate:'양도양수 종료일',noticeNo:'공고번호',noticeDate:'공고일',oldCompany:'이전 업체',
  successor:'후속 제품',successorCount:'후속 제품 수',newCode:'새 보험코드',newCodeBasis:'새 코드 근거',otherCandidates:'다른 후보',specialClass:'특수관리',packs:'포장',
  officialSpec:'공식 규격',hospSpec:'병원 규격',notices:'공고',note:'메모',members:'같은 코드 원내코드',latestDate:'최근 공고일',count:'개수',compared:'비교',codes:'코드',
  changes:'바뀐 내역',bidGroup:'입찰그룹',basisNote:'근거 설명',reason:'사유',noticeId:'공지 번호',kind:'구분',itemSeq:'품목기준코드',date:'날짜',basis:'근거',
  stdCode:'표준코드',productCode:'제품코드',spec:'규격'};
const KV_HIDE=new Set(['prefix8','score','specMatch','candMatch']);   // 계산에만 쓰는 값(화면에는 안 보임)
const BASIS={PRODUCT:'후속 제품의 제품코드',BID:'입찰 후보 코드(앞 8자리 같음)',CHECK:'새 보험코드 확인 필요'};
/* 심평원 제품명의 '&nbsp;' 같은 표기를 글자로(기존 화면 TextFormat 과 같게). 결과는 다시 esc() 해서 쓴다 */
const nm=s=>{if(s==null)return '';s=String(s);if(s.indexOf('&')<0)return s;const t=document.createElement('textarea');t.innerHTML=s;return t.value.replace(/\u00a0/g,' ')};
const DEMO_TAG=' <span class="tag demo" title="시연용 가짜 데이터(MDC-028)">시연용 데이터</span>';
const JOBKIND={STD_LOAD:'표준코드 적재',CHECK_RUN:'점검 실행',MFDS_FETCH:'식약처 수집'};
const VST={COMPLETED:'완료',STARTING:'적재 중',STARTED:'적재 중',STOPPING:'멈추는 중',STOPPED:'중단됨',FAILED:'실패',ABANDONED:'중단됨'};
/* 처리 근거 메모에 자주 쓰는 말(12-08 실무 UX). 고르면 메모와 처리 구분이 채워지고, 고쳐 쓸 수 있다 */
const PHRASES={
  'CHK-001':[['원료·소모품이라 보험 청구 대상이 아님(비급여)','EXCEPT'],['보험코드 오기 수정을 전산팀에 요청함','DONE']],
  'CHK-002':[['비급여 품목으로 확인함','EXCEPT'],['현재 판에서 빠진 코드, 대체 코드로 연결 변경 제안함','DONE']],
  'CHK-003':[['허가 취소 확인, 대체 품목으로 바꾸도록 요청함','DONE'],['남은 재고 소진 뒤 사용 중단 예정','DONE']],
  'CHK-004':[['후속 제품 코드로 연결 변경 제안함','DONE'],['양도양수 확인, 다음 입찰에 새 코드 반영 예정','DONE']],
  'CHK-005':[['같은 약을 규격·포장별로 나눈 원내코드라 정상','EXCEPT'],['중복 원내코드 정리를 요청함','DONE']],
  'CHK-006':[['공고마다 공급 업체가 달라 코드가 바뀐 것, 정상','EXCEPT'],['최신 공고 코드로 맞추도록 요청함','DONE']],
  'CHK-010':[['원내 마약 표시 추가를 요청함','DONE']],
  'CHK-012':[['포장 단위 표기 차이로 함량은 같음, 정상','EXCEPT'],['병원 규격 표기 수정을 요청함','DONE']],
  'EXT-001':[['공급중단 확인, 대체 품목 검토를 요청함','DONE'],['원내 재고·공급 문제 없음 확인','EXCEPT']],
  'EXT-002':[['회수 대상 제조번호 원내 재고 없음 확인','EXCEPT'],['회수 대상 재고를 반품 처리함','DONE']]
};
const COMMON_PHRASES=[['확인 결과 문제 없음','EXCEPT']];
const phraseSelect=(rule,id)=>`<select id="${id}" title="자주 쓰는 근거를 고르면 메모가 채워집니다"><option value="">자주 쓰는 근거 고르기…</option>${[...(PHRASES[rule]||[]),...COMMON_PHRASES].map(([t,st])=>`<option value="${esc(t)}" data-st="${st}">${esc(t)} (${esc(ST[st])})</option>`).join('')}</select>`;
const wirePhrase=(selId,noteId,stId)=>{const ph=$('#'+selId);if(!ph)return;ph.onchange=()=>{const o=ph.selectedOptions[0];if(!o||!o.value)return;$('#'+noteId).value=o.value;if(o.dataset.st&&$('#'+stId)){const s=$('#'+stId),was=s.value;s.value=o.dataset.st;s.dispatchEvent(new Event('change'));if(was!==s.value){s.classList.toggle('flash',false);void s.offsetWidth;s.classList.toggle('flash',true)}}$('#'+noteId).focus()}};
const SELR=new Set();      // 점검대상 관리에서 고른 결과 번호(한꺼번에 처리)
let PREFILL=null;          // 제조사 변경 안내에서 연 연결 변경 제안에 미리 채울 값
let NOTE_FOCUS=false;
let IS_ADMIN=false,CAN_PROPOSE=false,CAN_DECIDE=false,ME=null,VERS=[],STD=null,RULES=[],OPEN=0,PAGE=1,PAGES=1,LPAGE=1,LPAGES=1,cur='home';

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
  // 되돌리기 어려운 확인 창에서 Enter 연타로 확정되지 않게, 단추가 둘 이상이면 마지막(아니오·닫기)에 포커스
  setTimeout(()=>{const bs=$$('#dlg-btn button');(bs[bs.length-1]||bs[0]).focus()},0);
}
const msg=(t,after)=>dialog('알림',esc(t),[['확인',after]]);
const send=(url,method,body)=>api(url,{method,headers:Object.assign({'Accept':'application/json',[ME.csrfHeader]:ME.csrfToken},body instanceof FormData?{}:{'Content-Type':'application/json'}),body:body instanceof FormData?body:JSON.stringify(body)});
const dt=v=>String(v||'').slice(0,16).replace('T',' ');   // 2026-12-07T16:25:15 -> 2026-12-07 16:25

/* 표(그리드): 줄 선택·방향키·두 번 누르기 */
function grid(host,cols,rows,o){
  o=o||{};host._cols=cols;host._rows=rows;host._o=o;
  host.innerHTML='<table><colgroup><col style="width:40px">'+cols.map(c=>`<col style="width:${c.w}px">`).join('')+'</colgroup><thead><tr><th>No</th>'+cols.map(c=>`<th>${esc(c.t)}</th>`).join('')+'</tr></thead><tbody>'+
    (rows.length?rows.map((r,ri)=>`<tr data-ri="${ri}" class="${o.rowCls?o.rowCls(r):''}${o.key&&host._sel===o.key(r)?' sel':''}"><td class="n">${o.noNum&&o.noNum(r)?'':ri+1+(o.start||0)}</td>`+cols.map(c=>{const v=c.v(r);return `<td class="${c.a||''}${c.cls&&c.cls(r)?' '+c.cls(r):''}" title="${esc(v==null?'':v)}">${c.h?c.h(r):esc(v)}</td>`}).join('')+'</tr>').join(''):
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
const fmRows=rows=>rows.map(r=>'<tr>'+r.map((c,ix)=>ix%2?`<td class="${c.a||''}" title="${esc(c.v==null?'':c.v)}">${c.h!=null?c.h:esc(c.v)}</td>`:`<th>${esc(c)}</th>`).join('')+'</tr>').join('');
const cols4=w=>`<colgroup><col style="width:${w}px"><col><col style="width:${w}px"><col></colgroup>`;   // 라벨 칸만 고정 폭, 값 칸은 나머지를 똑같이 나눠 가진다
const COLS4=cols4(150);

/* 탭 */
const DETAIL_SCR=['items','std','review','prop'];
$('#mdi').addEventListener('wheel',e=>{if(e.deltaY){e.preventDefault();e.currentTarget.scrollLeft+=e.deltaY}},{passive:false});
function go(p){
  cur=p;
  $$('#mdi button').forEach(b=>b.setAttribute('aria-selected',b.dataset.s===p));
  const tb=$('#mdi button[aria-selected=true]');if(tb)tb.scrollIntoView({block:'nearest',inline:'nearest'});
  $$('.scr').forEach(x=>x.classList.toggle('on',x.id==='s-'+p));
  $('#detail').classList.toggle('off',!DETAIL_SCR.includes(p));
  DET.mode=p;DET.id=null;DET.data=null;DET.res=null;DET.tab=p==='review'?'handle':p==='prop'?'check':'std';
  draw();sbmsg('준비');
}
const draw=()=>({home:drawHome,items:drawItems,std:drawStd,link:drawLink,review:drawReview,prop:drawProp,bids:drawBids,ext:drawExt,year:drawYear,impact:drawImpact,log:drawLog,base:drawBase,set:drawSet,acc:drawAcc})[cur]();

/* 점검현황 */
async function drawHome(){
  try{
    const [d,run]=await Promise.all([api('/api/dashboard'),api('/api/checks/runs/latest').catch(()=>null)]);
    RULES=d.rules;OPEN=d.problemCount;setStd(d.std);
    const c=d.cards, std=d.std, urgent=d.rules.filter(r=>r.countsInDashboard).reduce((s,r)=>s+r.urgentOpen,0);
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
      {t:'코드',w:90,a:'c',v:r=>r.ruleId},{t:'점검항목',w:420,v:r=>rname(r.name)},
      {t:'대상',w:90,a:'r',v:r=>fmt(r.total)},{t:'미처리',w:90,a:'r',v:r=>fmt(r.openCount),cls:r=>r.openCount?'red':''},
      {t:'우선검토',w:90,a:'r',v:r=>fmt(r.urgentOpen),cls:r=>r.urgentOpen?'red':''},
      {t:'처리 끝남',w:90,a:'r',v:r=>fmt(r.total-r.openCount)},{t:'처리율',w:90,a:'r',v:pct}
    ],[...d.rules,T],{rowCls:r=>r.tot?'tot':(r.countsInDashboard===false?'ref':''),noNum:r=>r.tot,
      dbl:r=>{if(r.ruleId){$('#i-chk').value=r.ruleId;go('items')}}});
    fillRuleOptions();
    drawTodo(d);
  }catch(e){msg(e.message)}
}
/* 오늘 할 일(12-08 실무 UX): 숫자 표를 읽지 않아도 지금 손댈 곳을 누르면 바로 그 목록으로 간다 */
async function drawTodo(d){
  const box=$('#h-todo'),items=[];
  if(!box.querySelector('button'))box.innerHTML='<b>오늘 할 일</b><span class="none">확인 중…</span>';
  // 제조사 변경·식약처 수집 상태는 따로 물어야 하므로 한꺼번에 보낸다
  const [mk,mf,lk,pend]=await Promise.all([CAN_PROPOSE?api('/api/maker-changes').catch(()=>null):null,api('/api/mfds/status').catch(()=>null),
    CAN_PROPOSE?api('/api/links').catch(()=>null):null,
    CAN_DECIDE&&d.cards.pendingProposals>0?api('/api/proposals?status=PENDING').catch(()=>null):null]);
  if(CAN_PROPOSE){
    d.rules.filter(r=>r.countsInDashboard&&r.urgentOpen>0).sort((a,b)=>b.urgentOpen-a.urgentOpen)
      .forEach(r=>items.push({cls:'red',t:`${r.ruleId} 우선 검토 ${fmt(r.urgentOpen)}건`,tip:rname(r.name),go:()=>openReview(r.ruleId,true)}));
    const rest=d.rules.filter(r=>r.countsInDashboard&&r.openCount>r.urgentOpen).reduce((s,r)=>s+r.openCount-r.urgentOpen,0);
    const restRules=d.rules.filter(r=>r.countsInDashboard&&r.openCount>r.urgentOpen);
    if(rest)items.push({t:`그 밖의 미처리 ${fmt(rest)}건`,tip:'우선 검토가 아닌 미처리: '+restRules.map(r=>r.ruleId+' '+fmt(r.openCount-r.urgentOpen)).join(', ')+'. 누르면 '+restRules[0].ruleId+'부터 엽니다.',go:()=>{const r=d.rules.find(x=>x.countsInDashboard&&x.openCount>x.urgentOpen);openReview(r.ruleId,false)}});
    // 포장코드로 이었지만 업체명이 달라 사람이 봐야 하는 연결(보험코드 연결 탭의 '확인 필요')
    const pc=lk&&lk.counts?lk.counts.filter(c=>c.method==='PACK_CHECK').reduce((a,c)=>a+c.itemCount,0):0;
    if(pc)items.push({t:`연결 확인 필요 ${fmt(pc)}건`,tip:'포장코드로 이었지만 업체명이 달라 확인이 필요한 품목',go:()=>{$('#l-view').value='check';go('link')}});
    const n=mk?mk.filter(r=>xstate(r)==='TODO').length:0;
    if(n)items.push({t:`제조사 변경 연결 필요 ${fmt(n)}건`,tip:'병원 게시판 제조사 변경 안내 중 아직 새 코드로 바꾸지 않은 약',go:()=>{$('#x-kind').value='maker';$('#x-st').value='TODO';go('ext')}});
  }
  if(CAN_DECIDE&&d.cards.pendingProposals>0){
    // 내가 낸 제안은 내가 결재할 수 없다(MDC-002). 할 일에는 내가 결재할 수 있는 것만 센다
    const mine=pend?pend.filter(p=>p.proposedByLogin===ME.name).length:0,n=d.cards.pendingProposals-mine;
    if(n>0)items.push({cls:'red',t:`승인 대기 ${fmt(n)}건`,tip:'승인함에서 결재'+(mine?` (내가 낸 ${fmt(mine)}건은 다른 승인자가 결재)`:''),go:()=>{$('#p-st').value='PENDING';go('prop')}});
  }
  if(mf&&mf.enabled&&mf.lastFetch&&!mf.lastFetch.success)items.push({cls:'red',t:`식약처 수집 실패 ${dt(mf.lastFetch.finishedAt||mf.lastFetch.startedAt)}`,tip:mf.lastFetch.message||'',go:()=>{$('#x-kind').value='mfds';go('ext')}});
  box.innerHTML='<b>오늘 할 일</b>'+(items.length?items.map((x,i)=>`<button class="b sm${x.cls?' '+x.cls:''}" data-i="${i}" title="${esc(x.tip||'')}">${esc(x.t)}</button>`).join(''):'<span class="none">지금 급하게 손댈 일이 없습니다.</span>');
  $$('#h-todo button[data-i]').forEach(b=>b.onclick=()=>items[+b.dataset.i].go());
}
/* 점검대상 관리를 그 규칙·미처리로 연다 */
function openReview(rule,urgent){
  $('#r-rule').innerHTML||($('#r-rule').innerHTML=reviewRuleOptions());
  $('#r-rule').value=rule;$('#r-st').value='OPEN';$('#r-urg').value=urgent?'1':'';$('#r-q').value='';go('review');
}
const ruleOptions=()=>RULES.map(r=>`<option value="${r.ruleId}">${r.ruleId} ${esc(rname(r.name))}</option>`).join('');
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
      {t:'원내코드',w:100,v:r=>r.hospCode},{t:'성분명·제품명',w:280,v:r=>r.ingredient,h:r=>esc(r.ingredient)+(r.demo?DEMO_TAG:'')},{t:'규격',w:120,v:r=>r.spec},
      {t:'입찰그룹',w:100,v:r=>r.bidGroup},{t:'퇴장',w:44,a:'c',v:r=>r.exitPrevent?'Y':''},{t:'보험코드',w:96,a:'c',v:r=>r.insCode},
      {t:'공식 제품명',w:260,v:r=>nm(r.productName)},{t:'연결방식',w:110,v:r=>linkLabel(r.linkMethod)},
      {t:'검토 대상 규칙',w:190,v:r=>(r.checks||'').replace(/,/g,', '),cls:()=>'red'}
    ],d.rows,{key:r=>r.itemId,start:(PAGE-1)*d.size,sel:r=>openDetail(r.itemId),empty:'조건에 맞는 약품이 없습니다.'});
    clearDetail('#g-items');
    if(PREFILL){const ix=d.rows.findIndex(r=>r.itemId===PREFILL.itemId);if(ix>=0){DET.tab='propose';pick($('#g-items'),ix)}else PREFILL=null}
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
const TABS_ITEMS=[['std','공식 코드'],['chk','점검'],['notice','공고 이력'],['link','연결'],['pay','급여 조회'],['propose','연결 변경 제안']];
const TABS_REVIEW=[['handle','처리'],['why','점검 근거'],['std','공식 코드'],['notice','공고 이력'],['propose','연결 변경 제안']];
const TABS_PROP=[['check','승인 전 확인'],['new','새 코드 공식 행'],['old','지금 코드 공식 행']];
const tbl=(cols,rows,empty)=>rows&&rows.length?`<div class="grid" style="flex:1"><table><thead><tr>${cols.map(c=>`<th>${c[0]}</th>`).join('')}</tr></thead><tbody>${rows.map(r=>'<tr>'+cols.map(c=>{const v=c[1](r);return `<td class="${c[2]||''}" title="${esc(v)}">${esc(v)}</td>`}).join('')+'</tr>').join('')}</tbody></table></div>`:`<div style="color:#6B7B8F;padding:12px">${empty}</div>`;
const fv=(k,v)=>{   // 근거 값 하나를 말로
  if(v==null||v==='')return '';
  if(k==='newCodeBasis')return BASIS[v]||v;
  if(typeof v==='boolean')return v?'예':'아니오';
  if(Array.isArray(v))return v.map(x=>fv('',x)).filter(Boolean).join(', ');
  if(typeof v==='object'){
    if(v.productName!=null)return nm(v.productName)+(v.company?' ('+v.company+')':'')+(v.productCode?' · 제품코드 '+v.productCode:'')+(v.stdCode?' · 표준코드 '+v.stdCode:'');
    return Object.entries(v).filter(([kk,vv])=>!KV_HIDE.has(kk)&&vv!=null&&vv!=='').map(([kk,vv])=>(KV[kk]||kk)+' '+fv(kk,vv)).join(' · ');
  }
  return k==='productName'?nm(v):String(v);
};
const kvTable=o=>{const rows=Object.entries(o||{}).filter(([k,v])=>!KV_HIDE.has(k)&&v!==null&&v!==''&&!(Array.isArray(v)&&!v.length));
  return rows.length?`<table class="fm">${rows.map(([k,v])=>`<tr><th style="width:36%">${esc(KV[k]||k)}</th><td>${esc(fv(k,v))}</td></tr>`).join('')}</table>`:'<div style="color:#6B7B8F;padding:12px">표시할 근거가 없습니다.</div>'};
function renderDetail(){
  if(DET.mode==='prop')return renderProp();
  if(DET.mode==='std')return renderStdDetail();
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
    ['원내코드',{v:i.hospCode,a:'c',h:esc(i.hospCode)+(i.demo?DEMO_TAG:'')},'입찰그룹',{v:i.bidGroup||'',a:'c'}],
    ['성분명·제품명',{v:i.ingredient},'규격',{v:i.spec||''}],
    // 공고 보험코드: 9자리로 맞춘 값이 없으면 내역서 원본 값을 빨간 글씨로(CHK-001 형식 오류 원인이 보이게)
    ['현재 보험코드',{v:i.insCode||'',a:'c'},'공고 보험코드',i.hospInsCode?{v:i.hospInsCode,a:'c'}
      :{v:i.insCodeRaw||'',a:'c',h:i.insCodeRaw?`<span class="red" title="9자리 보험코드 형식이 아닌 내역서 원본 값">${esc(i.insCodeRaw)}</span>`:''}],
    ['제형',{v:i.form||'',a:'c'},'업체',{v:i.company||''}],
    ['퇴장방지',{v:i.exitPrevent?'Y':'N',a:'c'},'공고 등장 횟수',{v:fmt(i.appearCount),a:'r'}],
    ['최초 공고',{v:(i.firstNoticeNo||'')+' '+(i.firstNoticeDate||''),a:'c'},'후보 보험코드',{v:(i.candCodes||'').replace(/,/g,', ')}]
  ]);
  const B={
    std:()=>tbl([['표준코드',r=>r.stdCode,'c'],['제품명',r=>nm(r.productName)],['업체',r=>r.company],['규격',r=>r.spec],['취소일',r=>r.cancelDate||'','c'],['양도양수 종료',r=>r.transferEndDate||'','c']],d.std,'연결된 공식 코드가 없습니다.'),
    chk:()=>tbl([['규칙',r=>r.ruleId,'c'],['점검항목',r=>rname(r.ruleName)],['근거',r=>(r.causeValue||'').replace(/\|/g,' · ')],['처리 상태',r=>ST[r.status]||r.status,'c'],['우선',r=>r.priorityFlag==='URGENT'?'우선 검토':'','c']],d.checks,'이 약품에 걸린 검토 대상이 없습니다.'),
    notice:()=>tbl([['공고번호',r=>r.noticeNo,'c'],['공고일',r=>r.postedDate,'c'],['구분',r=>KIND[r.kind]||r.kind,'c'],['행',r=>r.rowNo,'r'],['공고 보험코드',r=>r.insCodeRaw||'','c'],['업체',r=>r.company||'']],d.notices,'공고 이력이 없습니다.'),
    link:()=>{const l=d.currentLink,p=d.pastLinks||[];
      return tbl([['구분',r=>r.k,'c'],['연결 방식',r=>linkLabel(r.linkMethod)],['보험코드',r=>r.insCode||'','c'],['기준판',r=>r.baseDate||'','c'],['만든 시각',r=>dt(r.createdAt),'c']],
        [...(l?[Object.assign({k:'현재'},l)]:[]),...p.map(x=>Object.assign({k:'이전'},x))],'연결 기록이 없습니다.')},
    propose:()=>proposeBox(),
    pay:()=>payBox(),
    why:()=>DET.res?kvTable(DET.res.detail):'',
    handle:()=>{const r=DET.res&&DET.res.row;if(!r)return '';
      const done=r.status!=='OPEN',grp=(RULES.find(x=>x.ruleId===r.ruleId)||{}).countByGroup;
      return `<table class="fm"><tr><th style="width:28%">점검항목</th><td>${esc(r.ruleId)} · 단계 ${esc(RUN[r.runState]||r.runState)}${r.priorityFlag==='URGENT'?' · <span class="red">우선 검토</span>':''}</td></tr>
        <tr><th>처리 상태</th><td>${esc(ST[r.status]||r.status)}${done?' · '+esc(r.handledByName||'')+' '+esc(dt(r.handledAt)):''}</td></tr>
        ${done?`<tr><th>근거 메모</th><td>${esc(r.note||'')}</td></tr>`+(IS_ADMIN&&r.runState!=='RESOLVED'?`<tr><th>잘못 처리했으면</th><td><button class="b sm" id="h-reopen">미처리로 되돌리기</button> <span style="color:#6B7B8F">관리자만. 사유가 이력에 남습니다.</span></td></tr>`:''):!CAN_PROPOSE?`<tr><th>처리</th><td style="color:#6B7B8F">처리는 담당자·관리자가 합니다.</td></tr>`:
        `<tr><th>처리</th><td class="ed"><select id="h-st"><option value="DONE">조치완료</option><option value="EXCEPT">정상(예외)</option></select></td></tr>
         <tr><th>자주 쓰는 근거</th><td class="ed">${phraseSelect(r.ruleId,'h-ph')}</td></tr>
         <tr><th>근거 메모</th><td class="ed"><div style="display:flex;gap:4px"><input id="h-note" type="text" maxlength="500" style="flex:1;min-width:0" placeholder="근거를 꼭 적어 주세요. Ctrl+Enter 로 저장합니다."><button class="b sm pri" id="h-save">조치완료로 저장</button></div></td></tr>`+
         (grp?`<tr><th>함께 처리</th><td style="color:#B42318">같은 보험코드 그룹의 미처리 줄이 함께 처리됩니다.</td></tr>`:'')}</table>`}
  };
  $('#d-body').innerHTML=B[DET.tab]();
  const sv=$('#h-save');if(sv){sv.onclick=saveHandle;wirePhrase('h-ph','h-note','h-st');
    // 처리는 되돌리기 어렵다(관리자만 되돌림). 단추에 지금 고른 처리 구분을 보이고, 실수로 Enter 한 번에 저장되지 않게 Ctrl+Enter 로만 저장
    const lab=()=>{sv.textContent=ST[$('#h-st').value]+'로 저장'};$('#h-st').addEventListener('change',lab);lab();
    $('#h-note').addEventListener('keydown',e=>{if(e.key==='Enter'&&(e.ctrlKey||e.metaKey)){e.preventDefault();saveHandle()}});
    if(NOTE_FOCUS){NOTE_FOCUS=false;$('#h-note').focus()}}   // 처리 후 다음 줄이 열리면 바로 이어 적을 수 있게
  const ro=$('#h-reopen');if(ro)ro.onclick=reopenHandle;
  if(DET.tab==='propose')wirePropose();
  if(DET.tab==='pay')wirePay();
}
async function saveHandle(){
  const r=DET.res.row,note=$('#h-note').value.trim();
  if(!note){msg('근거 메모를 적어 주세요.');return}
  const host=$('#g-review'),ix=Math.max(0,(host._rows||[]).findIndex(x=>x.row.resultId===r.resultId)),st=$('#h-st').value;
  try{const res=await send('/api/checks/'+r.resultId,'PUT',{status:st,note});
    const what=r.hospCode+(res&&res.handled>1?' 외 같은 그룹 '+fmt(res.handled-1)+'건':'');
    // 확인 창 없이 같은 자리의 다음 줄을 바로 연다(미처리만 보는 중이면 처리한 줄이 빠지고 다음 줄이 올라온다)
    await drawReview();refreshRuleCounts();
    const rows=host._rows||[];
    if(rows.length){DET.tab='handle';NOTE_FOCUS=true;pick(host,Math.min(ix,rows.length-1));sbmsg(what+' 처리 완료('+ST[st]+'). 다음 줄을 열었습니다.')}
    else sbmsg(what+' 처리 완료('+ST[st]+'). 이 조건의 줄을 모두 처리했습니다.');
  }catch(e){msg(e.message)}
}
/* 잘못 처리한 것을 미처리로 되돌리기(관리자, 사유 필수). 처리 기록은 이력에 남는다 */
function reopenHandle(){
  const r=DET.res.row;
  dialog('미처리로 되돌리기',`<div style="margin-bottom:6px">${esc(r.ruleId)} · ${esc(r.hospCode)} · 지금 ${esc(ST[r.status]||r.status)}</div><span class="fi"><span class="lb">사유</span><input id="ro-why" class="req" style="width:300px" maxlength="500"></span>`,
    [['되돌리기',()=>{const why=$('#ro-why').value.trim();if(!why){$('#ro-why').focus();sbmsg('되돌리는 사유를 적어 주세요.');return false}
      send('/api/checks/'+r.resultId+'/reopen','PUT',{reason:why}).then(async x=>{sbmsg(r.hospCode+(x.handled>1?' 외 같은 그룹 '+fmt(x.handled-1)+'건':'')+'을(를) 미처리로 되돌렸습니다.');
        await drawReview();refreshRuleCounts()}).catch(e=>setTimeout(()=>msg(e.message),50))}],['닫기']]);
  setTimeout(()=>$('#ro-why').focus(),10);
}

/* 표준코드 검색(모든 역할): 현재 판에서 제품명·성분명·코드로 찾는다 */
let SPAGE=1,SPAGES=1;
async function drawStd(){
  const q=$('#sd-q').value.trim();
  try{
    const d=await api('/api/std/search?'+new URLSearchParams({q,page:SPAGE}));
    SPAGE=d.page;SPAGES=Math.max(1,Math.ceil(d.total/d.size));
    $('#sd-cnt').textContent=fmt(d.total);$('#sd-page').textContent=SPAGE+' / '+SPAGES;
    $('#sd-prev').disabled=SPAGE<=1;$('#sd-next').disabled=SPAGE>=SPAGES;
    const note=!d.version?'적재된 표준코드 판이 없습니다.':d.hint?d.hint:!q?'검색어를 넣고 검색을 누르세요(제품명·성분명·표준코드·보험코드).'
      :/[A-Za-z]{3,}/.test(q)?'조건에 맞는 표준코드가 없습니다. 심평원 표준코드에는 영문 성분명이 없습니다. 한글 성분명(예: Filgrastim → 필그라스팀)이나 제품명·보험코드로 찾아 보세요.'   // U-16
      :'조건에 맞는 표준코드가 없습니다.';
    grid($('#g-std'),[
      {t:'표준코드',w:130,a:'c',v:r=>r.stdCode},{t:'보험코드',w:96,a:'c',v:r=>r.std9},{t:'제품코드',w:96,a:'c',v:r=>r.productCode||''},
      {t:'제품명',w:380,v:r=>nm(r.productName)},{t:'업체',w:160,v:r=>r.company||''},{t:'규격',w:110,v:r=>r.spec||''},
      {t:'취소일',w:90,a:'c',v:r=>r.cancelDate||''},{t:'양도양수 종료',w:100,a:'c',v:r=>r.transferEndDate||''}
    ],d.rows||[],{key:r=>r.stdId,start:(SPAGE-1)*d.size,rowCls:r=>r.cancelDate||r.transferEndDate?'ref':'',sel:r=>openStd(r.stdId),empty:note});
    clearDetail('#g-std');
  }catch(e){msg(e.message)}
}
$('#sd-go').onclick=()=>{SPAGE=1;drawStd()};
$('#sd-q').addEventListener('keydown',e=>{if(e.key==='Enter'){SPAGE=1;drawStd()}});
$('#sd-prev').onclick=()=>{if(SPAGE>1){SPAGE--;drawStd()}};
$('#sd-next').onclick=()=>{if(SPAGE<SPAGES){SPAGE++;drawStd()}};
async function openStd(id){
  DET.id=id;
  let d=null;try{d=await api('/api/std/codes/'+id)}catch(e){if(DET.id===id)msg(e.message)}
  if(DET.id!==id)return;
  DET.data=d;renderDetail();
}
function renderStdDetail(){
  const d=DET.data;
  tabBar([['std','심평원 정보']],()=>{});
  $('#d-body').innerHTML='';
  if(!d||DET.id==null){
    $('#d-ver').textContent='';
    $('#d-form').innerHTML='<tr><td style="text-align:center;color:#6B7B8F;height:60px">목록에서 줄을 고르면 정보가 나옵니다.</td></tr>';return;
  }
  $('#d-ver').textContent=d.baseDate+' 판';
  $('#d-form').innerHTML=COLS4+fmRows([
    ['표준코드',{v:d.stdCode,a:'c'},'대표코드',{v:d.repCode||'',a:'c'}],
    ['보험코드(9자리)',{v:d.std9,a:'c'},'제품코드',{v:d.productCode||'',a:'c'}],
    ['제품명',{v:nm(d.productName)},'업체',{v:d.company||''}],
    ['규격',{v:d.spec||''},'품목기준코드',{v:d.itemSeq||'',a:'c'}],
    ['특수관리',{v:d.specialClass||'',a:'c'},'취소일',{v:d.cancelDate||'',a:'c'}],
    ['양도양수 종료',{v:d.transferEndDate||'',a:'c'},'사용',{v:d.cancelDate||d.transferEndDate?'종료':'사용 중',a:'c'}]
  ]);
}

/* 보험코드 연결: 방식별 현황, 확인 필요·연결 없음 목록, 자동 연결 실행 */
const LM={PRODUCT:'① 제품코드',REP:'②-1 대표코드',PACK_OK:'②-2 포장코드',PACK_CHECK:'②-2 확인 필요',NONE:'③ 연결 없음',MANUAL:'승인으로 바꿈'};
let LK=null;
async function drawLink(){
  try{
    const [sum,det]=await Promise.all([api('/api/links'),api('/api/links/details')]);
    LK={sum,det};
    const stale=sum.currentBaseDate&&sum.linkBaseDates.some(d=>d!==sum.currentBaseDate);
    $('#l-sum').textContent=(sum.currentBaseDate?'현재 판 '+sum.currentBaseDate+' · ':'현재 판이 없습니다. ')+'전체 '+fmt(sum.itemCount)+'개'+(sum.notRun?' · 아직 연결을 돌리지 않은 품목 '+fmt(sum.notRun)+'개':'')+(stale?' · 지금 판과 다른 판으로 연결된 품목이 있어 자동 연결을 다시 돌려야 합니다.':'');
    $('#l-methods').innerHTML=sum.counts.length?cols4(150)+fmRows(sum.counts.reduce((acc,c,i)=>{
      if(i%2===0)acc.push([LM[c.method]||c.method,{v:fmt(c.itemCount),a:'r'},'','']);else{acc[acc.length-1][2]=LM[c.method]||c.method;acc[acc.length-1][3]={v:fmt(c.itemCount),a:'r'}}
      return acc},[]).map(r=>[r[0],r[1],r[2],r[3]===''?{v:'',a:'r'}:r[3]])):'<tr><td style="text-align:center;color:#6B7B8F;height:40px">연결 결과가 없습니다. [자동 연결]을 눌러 주세요.</td></tr>';
    drawLinkList();
  }catch(e){msg(e.message)}
}
function drawLinkList(){
  if(!LK)return;
  const check=$('#l-view').value==='check',rows=check?LK.det.packChecks:LK.det.nones;
  $('#l-title').textContent=check?'확인 필요한 품목':'연결 없는 품목';$('#l-cnt').textContent=fmt(rows.length);
  // 두 번 누르면 그 약품의 연결 변경 제안을 사유와 함께 연다(담당자·관리자). 승인자는 약품 정보만
  const open=r=>{['#i-chk','#i-link','#i-g','#i-tj'].forEach(id=>{if($(id))$(id).value=''});$('#i-q').value=r.hospCode;PAGE=1;
    PREFILL=CAN_PROPOSE&&r.itemId?{itemId:r.itemId,why:check?'보험코드 연결 확인 필요: '+r.reason:'표준코드 파일에서 연결되지 않음(공고 보험코드 '+(r.insCodeRaw||r.insCode||'없음')+')',
      hint:check?'업체명이 다른 연결입니다. [공식 코드] 탭과 견주어 바꿔야 하면 새 보험코드를 적고 [제안]을 누르세요.':'아래 후보에서 맞는 공식 코드를 고르거나 새 보험코드를 적고 [제안]을 누르세요.'}:null;go('items')};
  grid($('#g-link'),check?[
    {t:'원내코드',w:100,v:r=>r.hospCode},{t:'성분명',w:260,v:r=>r.ingredient},{t:'규격',w:110,v:r=>r.spec||''},{t:'보험코드',w:90,a:'c',v:r=>r.insCode||''},
    {t:'병원 내역서 업체명',w:170,v:r=>r.hospCompany||''},{t:'표준코드 업체명',w:200,v:r=>r.stdCompanies||''},{t:'사유',w:300,v:r=>r.reason,cls:r=>r.uncomparable?'':'red'}
  ]:[
    {t:'원내코드',w:100,v:r=>r.hospCode},{t:'성분명',w:300,v:r=>r.ingredient},{t:'규격',w:120,v:r=>r.spec||''},{t:'공고 보험코드',w:110,a:'c',v:r=>r.insCodeRaw||r.insCode||''}
  ],rows,{empty:check?'확인 필요한 품목이 없습니다.':'연결 없는 품목이 없습니다.',dbl:open});
  if(rows.length&&CAN_PROPOSE)$('#l-sum').textContent=$('#l-sum').textContent.replace(/ · 줄을 두 번.*$/,'')+' · 줄을 두 번 누르면 그 약품의 연결 변경 제안을 엽니다.';
}
$('#l-view').addEventListener('change',drawLinkList);
$('#l-run').onclick=()=>dialog('확인',esc('현재 표준코드 판으로 보험코드 자동 연결을 다시 돌립니다. 승인으로 바꾼 연결은 그대로 둡니다. 계속할까요?'),[['예',async()=>{
  sbmsg('자동 연결을 돌리는 중입니다…');
  try{const r=await send('/api/link/auto','POST');
    setTimeout(()=>msg(`${r.baseDate} 판으로 ${fmt(r.total)}개를 연결했습니다. ① ${fmt(r.product)} · ②-1 ${fmt(r.rep)} · ②-2 ${fmt(r.packOk)} · 확인 필요 ${fmt(r.packMismatch+r.packUncomparable)} · 연결 없음 ${fmt(r.none)} · 승인 연결 유지 ${fmt(r.manualKept)} (바뀜 ${fmt(r.changed)}, 그대로 ${fmt(r.unchanged)})`,()=>drawLink()),50);sbmsg('연결했습니다.')}
  catch(e){setTimeout(()=>msg(e.message),50)}
}],['아니오']]);

/* 점검대상 관리 */
/* 규칙 고르기에 미처리·우선 수를 붙인다(대시보드에서 받은 값이 있을 때) */
const reviewRuleOptions=()=>RULES.map(r=>`<option value="${r.ruleId}">${r.ruleId} ${esc(rname(r.name))}${r.openCount!=null?` · 미처리 ${fmt(r.openCount)}${r.countByGroup?'그룹':''}${r.urgentOpen?' · 우선 '+fmt(r.urgentOpen):''}`:''}</option>`).join('');
async function refreshRuleCounts(){
  try{const d=await api('/api/dashboard');RULES=d.rules;OPEN=d.problemCount;drawStatus();
    const sel=$('#r-rule'),v=sel.value;sel.innerHTML=reviewRuleOptions();sel.value=v}catch(e){}
}
const updBulk=()=>{$('#r-sel').textContent=fmt(SELR.size);$('#r-do').disabled=!SELR.size};
function reviewParams(){
  const p=new URLSearchParams({rule:$('#r-rule').value});
  // 미처리는 해소된 줄을 빼고 본다(대시보드 건수와 같게). 처리한 것·전체를 볼 때만 해소된 줄도 함께
  const st=$('#r-st').value;if(st)p.set('status',st);if(st!=='OPEN')p.set('all','true');
  if($('#r-urg').value)p.set('urgent','true');
  return p;
}
async function drawReview(){
  try{
    if(!RULES.length||RULES[0].openCount==null){try{RULES=(await api('/api/dashboard')).rules}catch(e){RULES=(await api('/api/checks/summary')).map(r=>({ruleId:r.ruleId,name:r.name,countByGroup:r.countByGroup}))}}
    const sel=$('#r-rule');
    if(!sel.options.length){sel.innerHTML=reviewRuleOptions();
      // 처음 열면 우선 검토가 가장 많은 규칙, 없으면 미처리가 있는 첫 규칙부터
      const first=[...RULES].filter(r=>r.countsInDashboard!==false&&r.urgentOpen>0).sort((a,b)=>b.urgentOpen-a.urgentOpen)[0]||RULES.find(r=>r.countsInDashboard!==false&&r.openCount>0);
      if(first)sel.value=first.ruleId}
    let rows=await api('/api/checks?'+reviewParams());
    const q=$('#r-q').value.trim().toLowerCase();
    if(q)rows=rows.filter(x=>(x.row.hospCode+' '+x.row.ingredient).toLowerCase().includes(q));
    $('#r-cnt').textContent=fmt(rows.length);
    const ids=new Set(rows.map(x=>x.row.resultId));[...SELR].forEach(i=>{if(!ids.has(i))SELR.delete(i)});updBulk();
    $('#r-bulk').style.display=CAN_PROPOSE?'':'none';
    $('#r-nocode').style.display=$('#r-rule').value==='CHK-001'?'':'none';
    grid($('#g-review'),[
      ...(CAN_PROPOSE?[{t:'선택',w:44,a:'c',v:()=>'',h:x=>x.row.status==='OPEN'?`<input type="checkbox" class="rk" data-id="${x.row.resultId}"${SELR.has(x.row.resultId)?' checked':''} aria-label="${esc(x.row.hospCode)} 고르기">`:''}]:[]),
      {t:'원내코드',w:100,v:x=>x.row.hospCode},{t:'성분명·제품명',w:280,v:x=>x.row.ingredient,h:x=>esc(x.row.ingredient)+(x.row.demo?DEMO_TAG:'')},{t:'규격',w:110,v:x=>x.row.spec||''},
      {t:'입찰그룹',w:90,v:x=>x.row.bidGroup||''},{t:'우선',w:70,a:'c',v:x=>x.row.priorityFlag==='URGENT'?'우선검토':'',cls:x=>x.row.priorityFlag==='URGENT'?'red':''},
      {t:'처리상태',w:90,a:'c',v:x=>ST[x.row.status]||x.row.status,cls:x=>x.row.status==='OPEN'?'red':''},
      {t:'단계',w:60,a:'c',v:x=>RUN[x.row.runState]||x.row.runState},{t:'근거',w:300,v:x=>(x.row.causeValue||'').replace(/\|/g,' · ')}
    ],rows,{key:x=>x.row.resultId,sel:x=>openDetail(x.row.itemId,x),empty:'조건에 맞는 점검 대상이 없습니다.'});
    clearDetail('#g-review');
  }catch(e){msg(e.message)}
}
['r-rule','r-st','r-urg'].forEach(id=>$('#'+id).addEventListener('change',()=>{SELR.clear();drawReview()}));
// 고르기 칸을 눌러도 줄 상세는 열지 않는다(목록을 훑으며 여러 줄을 고르게)
$('#g-review').addEventListener('click',e=>{const c=e.target.closest('input.rk');if(!c)return;e.stopPropagation();
  const id=+c.dataset.id;c.checked?SELR.add(id):SELR.delete(id);updBulk()},true);
$('#r-all').onclick=()=>{($('#g-review')._rows||[]).forEach(x=>{if(x.row.status==='OPEN')SELR.add(x.row.resultId)});$$('#g-review input.rk').forEach(c=>c.checked=true);updBulk()};
/* CHK-001 보험코드 없는 품목 고르기(MDC-013 ③). 기준은 서버 CheckViews.NO_CODE 와 같게: 없음·(빈칸)·-·빈 값.
   'A03900711'처럼 무언가 적힌 값은 코드 오류일 수 있어 고르지 않고 사람이 확인하게 남긴다 */
const NO_CODE=new Set(['없음','(빈칸)','','-']);
$('#r-nocode').onclick=()=>{
  const pick=($('#g-review')._rows||[]).filter(x=>x.row.ruleId==='CHK-001'&&x.row.status==='OPEN'&&x.row.runState!=='RESOLVED'&&NO_CODE.has((x.row.causeValue||'').trim()));
  SELR.clear();pick.forEach(x=>SELR.add(x.row.resultId));
  $$('#g-review input.rk').forEach(c=>c.checked=SELR.has(+c.dataset.id));updBulk();
  if(!pick.length){sbmsg('보험코드 칸이 비어 있는 미처리 품목이 없습니다.');return}
  $('#r-do').onclick();
  $('#bk-st').value='EXCEPT';
  $('#bk-note').value='코드 대상 아님: 보험코드가 없는 조제용 원료·소독제 등(입찰 내역서 표준코드 칸이 비어 있음)';
};
$('#r-none').onclick=()=>{SELR.clear();$$('#g-review input.rk').forEach(c=>c.checked=false);updBulk()};
$('#r-do').onclick=()=>{
  if(!SELR.size)return;
  if(SELR.size>1000){msg('한 번에 1,000건까지 처리할 수 있습니다. 조건을 좁혀 주세요(지금 '+fmt(SELR.size)+'건).');return}
  const rule=$('#r-rule').value,n=SELR.size;
  dialog('고른 '+fmt(n)+'건 한꺼번에 처리',`<table class="fm" style="width:520px"><tr><th style="width:24%">점검항목</th><td>${esc(rule)} · ${fmt(n)}건</td></tr>
    <tr><th>처리</th><td class="ed"><select id="bk-st"><option value="DONE">조치완료</option><option value="EXCEPT">정상(예외)</option></select></td></tr>
    <tr><th>자주 쓰는 근거</th><td class="ed">${phraseSelect(rule,'bk-ph')}</td></tr>
    <tr><th>근거 메모</th><td class="ed"><input id="bk-note" type="text" maxlength="500" style="width:100%" placeholder="고른 건 모두에 같은 근거가 남습니다."></td></tr></table>
    <div style="color:#6B7B8F;margin-top:6px">같은 보험코드 그룹(CHK-005)은 그룹 안의 줄이 함께 처리됩니다. 이미 처리된 줄은 건너뜁니다.</div>`,
    [['처리',()=>{const note=$('#bk-note').value.trim();if(!note){$('#bk-note').focus();sbmsg('근거 메모를 적어 주세요.');return false}
      const st=$('#bk-st').value;
      send('/api/checks/bulk','PUT',{ids:[...SELR],status:st,note}).then(r=>{SELR.clear();
        sbmsg(`${fmt(r.handled)}건 처리 완료(${ST[st]})${r.skipped?', '+fmt(r.skipped)+'건은 이미 처리·해소돼 건너뜀':''}.`);
        drawReview();refreshRuleCounts()}).catch(e=>setTimeout(()=>msg(e.message),50))}],['닫기']]);
  wirePhrase('bk-ph','bk-note','bk-st');
};
$('#r-q').addEventListener('keydown',e=>{if(e.key==='Enter')drawReview()});

/* 연결 변경 제안(담당자·관리자): 후보 보기 + 새 보험코드와 사유로 제안 */
/* 급여 조회: 품목 하나씩 심평원 약가 기준을 본다(외부 호출·잠시 걸림) */
const payBox=()=>`<div class="btns" style="margin-bottom:6px"><button class="b" id="pay-go">급여 여부 조회</button><span style="color:#6B7B8F">심평원 약가 기준 정보를 조회합니다. 품목 하나씩이며 잠시 걸릴 수 있습니다.</span></div><div id="pay-res"></div>`;
function wirePay(){
  const id=DET.id;
  $('#pay-go').onclick=async()=>{
    $('#pay-res').innerHTML='<div style="color:#6B7B8F;padding:6px">조회하는 중입니다…</div>';
    let r=null;
    try{r=await api('/api/items/'+id+'/reimbursement')}catch(e){if(DET.id===id&&DET.tab==='pay')$('#pay-res').innerHTML='<div class="red" style="padding:6px">'+esc(e.message)+'</div>';return}
    if(DET.id!==id||DET.tab!=='pay')return;
    const head=`<div style="padding:4px 2px">${esc(r.code||'')} · <b>${esc(r.ok?(r.rows&&r.rows.length?(r.rows[0].payType||'구분 없음'):'목록에 없음'):'확인할 수 없음')}</b> · ${esc(dt(r.checkedAt))}${r.cached?' · 저장된 결과':''}${r.ok?'':' · '+esc(r.message||'')}</div>`;
    const money=v=>v&&/^\d+$/.test(v)?fmt(+v):(v||'-');
    $('#pay-res').innerHTML=head+(r.ok&&r.rows&&r.rows.length?tbl([['적용일',x=>x.startDate||'','c'],['구분',x=>x.payType||'','c'],['상한금액',x=>money(x.maxPrice),'r'],['제품명',x=>x.name||''],['업체',x=>x.company||''],['규격',x=>x.spec||''],['단위',x=>x.unit||'','c'],['투여',x=>x.route||'','c'],['전문/일반',x=>x.rxType||'','c'],['변경 전',x=>x.changedFrom||''],['변경 후',x=>x.changedTo||'']],r.rows,''):'');
  };
}
function proposeBox(){
  return `<div style="display:flex;gap:6px;align-items:center">
      <span class="fi"><span class="lb">새 보험코드</span><input id="pr-code" maxlength="9" style="width:110px" placeholder="9자리 숫자"></span>
      <span class="fi" style="flex:1"><span class="lb">사유</span><input id="pr-why" type="text" maxlength="500" style="flex:1;min-width:0" placeholder="바꾸는 이유를 적어 주세요."></span>
      <button class="b" id="pr-go">제안</button></div>
    <div id="pr-cand" style="color:#6B7B8F">후보를 찾는 중…</div>`;
}
async function wirePropose(){
  const id=DET.id;
  // 점검 근거에 새 보험코드가 있으면(CHK-004 후속 제품 등) 미리 채운다. 기존 화면과 같게(12-07 흐름 점검 U-01)
  if(PREFILL&&PREFILL.itemId===id){if(PREFILL.code)$('#pr-code').value=PREFILL.code;$('#pr-why').value=PREFILL.why;
    sbmsg(PREFILL.hint||'제조사 변경 안내의 새 보험코드와 사유를 채웠습니다. 후보와 맞는지 확인하고 [제안]을 누르세요.');PREFILL=null}
  const ev=DET.mode==='review'&&DET.res?DET.res.detail:null;
  if(ev&&/^\d{9}$/.test(ev.newCode||'')&&!$('#pr-code').value){
    const sx=ev.successor;
    $('#pr-code').value=ev.newCode;
    $('#pr-why').value=DET.res.row.ruleId+(ev.transferEndDate?' 양도양수 종료('+ev.transferEndDate+')':'')
      +(sx?', 후속 제품 '+nm(sx.productName)+'('+(sx.company||'')+')':'')+(ev.newCodeBasis==='PRODUCT'?'의 제품코드':ev.newCodeBasis==='BID'?', 입찰 후보 코드(앞 8자리 같음)':'');
    sbmsg('점검 근거의 새 보험코드를 채웠습니다. 확인하고 [제안]을 누르세요.');
  }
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
      `<div class="grid" style="height:160px"><table style="width:100%;table-layout:fixed"><colgroup><col style="width:100px"><col><col style="width:150px"><col style="width:60px"><col style="width:90px"></colgroup><thead><tr><th>코드</th><th>제품명</th><th>업체</th><th>점수</th><th>판단</th></tr></thead><tbody>${c.candidates.map(x=>`<tr data-code="${esc(x.code)}"${x.score<65?' style="color:#777"':''}><td class="c">${esc(x.code)}</td><td>${esc(nm(x.productName))}</td><td>${esc(x.company)}</td><td class="r">${x.score}</td><td class="c" title="90점 이상 유력, 65점 이상 참고, 그 아래는 이름만 비슷해 직접 확인">${esc(x.strength||'')}</td></tr>`).join('')}</tbody></table></div>`:'후보가 없습니다.';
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
      {t:'번호',w:60,a:'c',v:x=>x.proposalId},{t:'원내코드',w:100,v:x=>x.hospCode},{t:'성분명·제품명',w:260,v:x=>x.ingredient,h:x=>esc(x.ingredient)+(x.demo?DEMO_TAG:'')},
      {t:'이전 코드',w:90,a:'c',v:x=>x.oldInsCode||''},{t:'새 코드',w:90,a:'c',v:x=>x.newInsCode},{t:'상태',w:80,a:'c',v:x=>PST[x.status]||x.status,cls:x=>x.status==='PENDING'?'red':''},
      ...(CAN_DECIDE?[{t:'제안자',w:90,v:x=>x.proposedByName||x.proposedByLogin||''}]:[{t:'반려 사유',w:220,v:x=>x.rejectReason||'',cls:x=>x.rejectReason?'red':''}]),{t:'제안 시각',w:140,a:'c',v:x=>dt(x.proposedAt)},{t:'사유',w:300,v:x=>x.reason||''},...(CAN_DECIDE?[{t:'반려 사유',w:220,v:x=>x.rejectReason||''}]:[])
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
  const stdCols=[['표준코드',r=>r.stdCode,'c'],['제품명',r=>nm(r.productName)],['업체',r=>r.company],['규격',r=>r.spec],['취소일',r=>r.cancelDate||'','c'],['양도양수 종료',r=>r.transferEndDate||'','c']];
  const B={
    check:()=>{
      const pc=d.precheck;
      // 같은 성분인지(참고, 승인을 막지 않음): 다른 약의 코드를 잘못 넣은 제안을 승인자가 놓치지 않게 한 줄 더 보인다
      const ig=d.ingredient,igw=!!(ig&&(ig.level==='FORM'||ig.level==='DIFF'));
      const rows=(pc&&pc.checks||[]).concat(ig?[{label:'같은 성분(참고)',res:{SAME:'같음',FORM:'주의',DIFF:'주의',UNKNOWN:'확인 불가'}[ig.level]||ig.level,detail:ig.detail}]:[]);
      // 상세 칸 높이가 낮다: 옆으로 넘치지 않게 칸 너비를 정하고 긴 내용은 말줄임(마우스를 올리면 전체), 4줄이 다 보이게 표 높이를 줄이지 않는다
      const t=pc&&pc.checks&&pc.checks.length?`<div class="grid" style="flex:none;overflow-x:hidden"><table style="width:100%;min-width:0"><colgroup><col style="width:130px"><col style="width:64px"><col></colgroup><thead><tr><th>확인 항목</th><th>결과</th><th>내용</th></tr></thead><tbody>${rows.map(c=>{const v=c.res||(c.passed?'통과':'실패'),bad=c.res?igw:!c.passed;
        return `<tr><td title="${esc(c.label)}">${esc(c.label)}</td><td class="c${bad?' red':''}">${esc(v)}</td><td${bad?' class="red"':''} title="${esc(c.detail||'')}">${esc(c.detail||'')}</td></tr>`}).join('')}</tbody></table></div>`:'<div style="color:#6B7B8F;padding:8px">승인 전 확인 기록이 없습니다.</div>';
      const can=p.status==='PENDING'&&!d.mine;
      // 상세 칸 높이가 낮아 경고는 결재 단추 줄 왼쪽에 둔다(확인 표 4줄이 잘리지 않게)
      const igm=igw?`<span class="red" style="margin-right:auto">${ig.level==='DIFF'?'주성분이 다릅니다. 새 코드의 제품명을 확인하세요.':'함량·제형이 다릅니다. 새 코드의 규격을 확인하세요.'}</span>`:'';
      // 버튼이 왜 없는지 알 수 있게, 내가 낸 제안일 때만 한 줄 알린다(MDC-002)
      return t+(p.status==='PENDING'&&d.mine?'<div style="color:#6B7B8F;padding:6px">본인이 낸 제안은 결재할 수 없습니다. 다른 승인자가 결재합니다.</div>':'')+
        (can?'<div class="btns" style="margin-top:4px;align-items:center">'+igm+'<button class="b" id="pp-ok">승인</button><button class="b" id="pp-no">반려</button></div>':'');
    },
    new:()=>tbl(stdCols,d.newStd,'새 코드에 해당하는 공식 행이 없습니다.'),
    old:()=>tbl(stdCols,d.oldStd,'지금 코드에 해당하는 공식 행이 없습니다.')
  };
  $('#d-body').innerHTML=B[DET.tab]();
  const ok=$('#pp-ok'),no=$('#pp-no');
  const ig=d.ingredient,igd=ig&&(ig.level==='FORM'||ig.level==='DIFF')?`<div class="red" style="margin-top:6px">${esc(ig.detail)}</div>`:'';
  if(ok)ok.onclick=()=>dialog('확인',esc('제안 '+p.proposalId+'번을 승인해 연결을 '+(p.oldInsCode||'없음')+' → '+p.newInsCode+' 로 바꿉니다. 계속할까요?')+igd,[['예',async()=>{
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

/* 연도별 입찰 비교: 정기 공고가 있는 두 해의 원내코드를 견준다(담당자·관리자) */
let YDIFF=null;
async function drawYear(){
  const q=new URLSearchParams();
  if($('#y-from').value)q.set('from',$('#y-from').value);
  if($('#y-to').value)q.set('to',$('#y-to').value);
  try{YDIFF=await api('/api/bids/year-diff?'+q)}
  catch(e){
    YDIFF=null;$('#y-sum').textContent=e.message;$('#y-cnt').textContent='0';
    grid($('#g-year'),[{t:'안내',w:600,v:r=>r}],[],{empty:'비교할 수 없습니다.'});return;
  }
  const c=YDIFF.counts;
  $('#y-from').placeholder=c.from;$('#y-to').placeholder=c.to;
  $('#y-sum').textContent=`${c.from}년 ${fmt(c.fromTotal)}개 → ${c.to}년 ${fmt(c.toTotal)}개 · 이어짐 ${fmt(c.kept)}(보험코드가 바뀜 ${fmt(c.keptCodeChanged)}) · 빠짐 ${fmt(c.gone)} · 새로 생김 ${fmt(c.added)}`;
  drawYearRows();
}
function drawYearRows(){
  if(!YDIFF)return;
  const v=$('#y-view').value,d=YDIFF;
  const one=[
    {t:'원내코드',w:100,v:r=>r.hospCode},{t:'보험코드',w:90,a:'c',v:r=>r.insCode||''},{t:'성분명',w:320,v:r=>r.ingredient},
    {t:'규격',w:120,v:r=>r.spec||''},{t:'입찰그룹',w:140,v:r=>r.bidGroup||''},{t:'퇴장방지',w:70,a:'c',v:r=>r.exitPrevent?'Y':''},{t:'공고번호',w:90,a:'c',v:r=>r.noticeNo||''}
  ];
  const two=[
    {t:'원내코드',w:100,v:r=>r.after.hospCode},{t:'성분명',w:320,v:r=>r.after.ingredient},{t:'규격',w:120,v:r=>r.after.spec||''},
    {t:d.counts.from+'년 보험코드',w:110,a:'c',v:r=>r.before.insCode||''},{t:d.counts.to+'년 보험코드',w:110,a:'c',v:r=>r.after.insCode||''},
    {t:'코드 바뀜',w:80,a:'c',v:r=>r.codeChanged?'바뀜':'',cls:r=>r.codeChanged?'red':''}
  ];
  const rows=v==='changed'?d.kept.filter(r=>r.codeChanged):v==='kept'?d.kept:d[v];
  $('#y-title').textContent=$('#y-view').selectedOptions[0].textContent;$('#y-cnt').textContent=fmt(rows.length);
  grid($('#g-year'),v==='changed'||v==='kept'?two:one,rows,{empty:'해당하는 품목이 없습니다.',dbl:r=>{const c=(r.after||r).hospCode;$('#i-q').value=c;PAGE=1;go('items')}});
}
$('#y-go').onclick=drawYear;
$('#y-view').addEventListener('change',drawYearRows);

/* 바깥 변경 확인: 제조사 변경(병원 게시판 안내)·식약처 공지 */
const XSTATE={APPLIED:'새 코드로 연결됨',PENDING:'제안 대기',TODO:'연결 변경 필요',NOT_IN_LIST:'병원 목록에 없음'};
const xstate=r=>r.itemId==null?'NOT_IN_LIST':r.insCodeNew&&r.insCodeNew===r.currentCode?'APPLIED':r.pendingProposalId!=null?'PENDING':'TODO';
let XPICK='';
async function drawExt(){
  const kind=$('#x-kind').value;
  $$('[data-x]').forEach(el=>{
    const role=el.dataset.role;
    el.style.display=el.dataset.x===kind&&!(role==='staff'&&!CAN_PROPOSE)&&!(role==='admin'&&!IS_ADMIN)?'':'none';
  });
  try{await (kind==='maker'?drawMaker():drawMfds())}catch(e){msg(e.message)}
}
async function drawMaker(){
  const all=await api('/api/maker-changes');
  const fs=$('#x-file'),keep=XPICK||fs.value;XPICK='';
  const files=[...new Set(all.map(r=>r.sourceFile))];
  fs.innerHTML='<option value="">전체</option>'+files.map(v=>`<option${v===keep?' selected':''}>${esc(v)}</option>`).join('');
  const rows=keep?all.filter(r=>r.sourceFile===keep):all, st=$('#x-st').value;
  const shown=st?rows.filter(r=>xstate(r)===st):rows;
  const n=k=>rows.filter(r=>xstate(r)===k).length;
  $('#x-sum').textContent=rows.length?`안내 ${fmt(rows.length)}행 · 병원 목록에 있음 ${fmt(rows.filter(r=>r.inHospitalList).length)} · 입찰 후보에 있음 ${fmt(rows.filter(r=>r.inCandidates).length)} · 연결 변경 필요 ${fmt(n('TODO'))} · 제안 대기 ${fmt(n('PENDING'))} · 새 코드로 연결됨 ${fmt(n('APPLIED'))}`
    :'올린 제조사 변경 안내가 없습니다. 병원 게시판에서 받은 안내 엑셀(xlsx)을 올려 주세요.';
  if(rows.length&&CAN_PROPOSE)$('#x-sum').textContent+='  ·  줄을 두 번 누르면 그 약품의 연결 변경 제안을 새 코드와 함께 엽니다.';
  $('#x-title').textContent='제조사 변경 목록';$('#x-cnt').textContent=fmt(shown.length);
  grid($('#g-ext'),[
    {t:'원내코드',w:90,v:r=>r.hospCodeOld||r.hospCodeNew||''},
    {t:'지금 상태',w:110,a:'c',v:r=>XSTATE[xstate(r)]+(r.pendingProposalId?' #'+r.pendingProposalId:''),cls:r=>xstate(r)==='TODO'?'red':''},
    {t:'이전 코드',w:84,a:'c',v:r=>r.insCodeOld||''},{t:'이전 제품명',w:170,v:r=>r.productOld||''},{t:'이전 업체',w:100,v:r=>r.companyOld||''},
    {t:'새 코드',w:84,a:'c',v:r=>r.insCodeNew||''},{t:'새 제품명',w:170,v:r=>r.productNew||''},{t:'새 업체',w:100,v:r=>r.companyNew||''},
    {t:'병원 목록',w:64,a:'c',v:r=>r.inHospitalList?'Y':''},{t:'입찰 후보',w:64,a:'c',v:r=>r.inCandidates?'Y':''},
    {t:'안내 파일',w:200,v:r=>r.sourceFile},{t:'행',w:44,a:'r',v:r=>r.rowNo}
  ],shown,{empty:'조건에 맞는 안내 행이 없습니다.',dbl:makerAction});
}
/* 제조사 변경 안내 한 줄 → 그 약품의 연결 변경 제안(새 코드·사유 채움). 이미 바뀌었거나 제안 중이면 약품 정보만 연다 */
function makerAction(r){
  const c=r.hospCodeOld||r.hospCodeNew,s=xstate(r);
  if(!r.itemId||!c){msg('병원 약품 목록에 없는 코드입니다. 처리할 것이 없습니다.');return}
  ['#i-chk','#i-link','#i-g','#i-tj'].forEach(id=>{if($(id))$(id).value=''});   // 다른 조건에 가려 안 보이는 일이 없게
  $('#i-q').value=c;PAGE=1;
  if(s==='TODO'&&CAN_PROPOSE&&/^\d{9}$/.test(r.insCodeNew||'')){
    PREFILL={itemId:r.itemId,code:r.insCodeNew,why:`제조사 변경 안내(${r.sourceFile} ${r.rowNo}행): ${r.productOld||r.insCodeOld}(${r.companyOld||''}) → ${r.productNew||r.insCodeNew}(${r.companyNew||''})`};
  }else{PREFILL=null;sbmsg(s==='PENDING'?'이미 제안 #'+r.pendingProposalId+' 이(가) 승인을 기다립니다.':s==='APPLIED'?'이미 새 코드로 연결돼 있습니다.':'약품 정보를 엽니다.')}
  go('items');
}
let MFD=null,XFETCH=null;
async function drawMfds(){
  const [mf,a,b,steps]=await Promise.all([api('/api/mfds/status'),api('/api/checks?rule=EXT-001'),api('/api/checks?rule=EXT-002'),api('/api/mfds/steps')]);
  MFD={mf,a,b,steps};
  $('#x-mf').innerHTML=mfdsRows(mf);
  const sg=n=>n==null?'-':(n>0?'+':'')+fmt(n),nn=n=>n==null?'-':fmt(n);
  grid($('#g-mstep'),[
    {t:'수집 시작',w:130,a:'c',v:s=>dt(s.fetch.startedAt)},{t:'방식',w:80,a:'c',v:s=>s.fetch.triggerType==='SCHEDULE'?'정한 시각':'지금 수집'},
    {t:'결과',w:60,a:'c',v:s=>s.fetch.success?'성공':'실패',cls:s=>s.fetch.success?'':'red'},
    {t:'받은 공급중단',w:100,a:'r',v:s=>nn(s.fetch.supplyTotal)},{t:'받은 회수',w:90,a:'r',v:s=>nn(s.fetch.recallTotal)},
    {t:'직전 대비 공급중단',w:130,a:'r',v:s=>sg(s.supplyDelta)},{t:'직전 대비 회수',w:110,a:'r',v:s=>sg(s.recallDelta)},
    {t:'새로 저장',w:80,a:'r',v:s=>nn(s.fetch.inserted)},{t:'걸린 원내 품목',w:100,a:'r',v:s=>nn(s.fetch.matchedItems)},
    {t:'새로 걸림',w:80,a:'r',v:s=>nn(s.newItems)},{t:'해소',w:60,a:'r',v:s=>nn(s.resolvedItems)},{t:'메모',w:300,v:s=>s.fetch.message||''}
  ],steps,{key:s=>s.fetch.fetchId,empty:'수집 기록이 없습니다.',sel:s=>{XFETCH=s.fetch.fetchId;$('#x-mview').value='new';drawMfdsList().catch(e=>msg(e.message))}});
  await drawMfdsList();
}
async function drawMfdsList(){
  const {mf,a,b,steps}=MFD;
  if($('#x-mview').value==='new'){
    // 고른 수집이 없으면 새 공지를 실제로 저장한 가장 최근 수집(실패·0건 수집은 늘 빈 목록이다)
    const ok=steps.find(x=>x.fetch.success&&x.fetch.inserted>0)||steps.find(x=>x.fetch.success)||steps[0];
    const id=XFETCH!=null?XFETCH:(ok?ok.fetch.fetchId:null);
    const rows=id!=null?await api('/api/mfds/fetches/'+id+'/new-notices?limit=200'):[];
    $('#x-sum').textContent=id!=null?'수집 '+id+'번에서 처음 저장한 공지입니다(원내 품목에 걸린 것이 먼저, 최대 200건).':'아직 수집한 공지가 없습니다.';
    $('#x-title').textContent='수집 '+(id!=null?id:'-')+'번에서 새로 생긴 공지';$('#x-cnt').textContent=fmt(rows.length);
    grid($('#g-ext'),[
      {t:'구분',w:110,v:r=>r.source==='SUPPLY'?'공급중단':'회수·판매중지'},{t:'공지 일자',w:100,a:'c',v:r=>r.reportDate||''},
      {t:'제품',w:300,v:r=>r.productName||''},{t:'업체',w:160,v:r=>r.company||''},{t:'사유',w:360,v:r=>r.reason||''},{t:'걸린 원내코드',w:170,v:r=>r.hospCodes||''}
    ],rows,{empty:'이번 수집에서 새로 생긴 공지가 없습니다.'});
    return;
  }
  const rows=[...a.map(x=>({kind:'공급중단',x})),...b.map(x=>({kind:'회수·판매중지',x}))];
  const fail=mf.lastFetch&&!mf.lastFetch.success?' · 마지막 수집 실패: '+(mf.lastFetch.message||''):'';
  $('#x-sum').textContent=(mf.enabled?'':'인증 키가 없어 수집이 꺼져 있습니다. ')+'해소되지 않은 걸린 원내 품목만 보입니다. 처리는 점검대상 관리에서 점검항목 EXT-001·EXT-002를 고르세요.'+fail;
  $('#x-title').textContent='식약처 공지에 걸린 원내 품목';$('#x-cnt').textContent=fmt(rows.length);
  grid($('#g-ext'),[
    {t:'구분',w:130,v:r=>r.kind,h:r=>esc(r.kind)+(r.kind==='공급중단'&&r.x.row.itemId?' <a href="/links/alternatives?item='+r.x.row.itemId+'" target="_blank" rel="noopener">대체 후보</a>':'')},{t:'원내코드',w:100,v:r=>r.x.row.hospCode},{t:'성분명·제품명',w:300,v:r=>r.x.row.ingredient,h:r=>esc(r.x.row.ingredient)+(r.x.row.demo?DEMO_TAG:'')},
    {t:'규격',w:110,v:r=>r.x.row.spec||''},{t:'우선',w:70,a:'c',v:r=>r.x.row.priorityFlag==='URGENT'?'우선검토':'',cls:r=>r.x.row.priorityFlag==='URGENT'?'red':''},
    {t:'처리상태',w:90,a:'c',v:r=>ST[r.x.row.status]||r.x.row.status,cls:r=>r.x.row.status==='OPEN'?'red':''},
    {t:'단계',w:60,a:'c',v:r=>RUN[r.x.row.runState]||r.x.row.runState},{t:'근거',w:380,v:r=>(r.x.row.causeValue||'').replace(/\|/g,' · ')}
  ],rows,{empty:mf.supplyCount+mf.recallCount?'걸린 원내 품목이 없습니다.':'아직 수집한 공지가 없습니다. 관리자가 [지금 수집]을 누르면 가져옵니다.'});
}
['x-kind','x-file','x-st'].forEach(id=>$('#'+id).addEventListener('change',drawExt));
$('#x-mview').addEventListener('change',()=>{if(MFD)drawMfdsList().catch(e=>msg(e.message))});
$('#x-collect').onclick=()=>collectMfds(drawExt);
$('#x-judge').onclick=async()=>{
  try{const r=await send('/api/maker-changes/judge','POST');msg('다시 판정했습니다. 안내 '+fmt(r.judged)+'행을 병원 목록·입찰 후보와 다시 맞췄습니다.',()=>drawExt())}catch(e){msg(e.message)}
};
$('#x-match').onclick=()=>dialog('확인',esc('저장된 식약처 공지로 원내 품목을 다시 대조합니다. EXT-001·002 결과가 해소·재발로 바뀔 수 있습니다. 계속할까요?'),[['예',async()=>{
  sbmsg('저장된 공지로 다시 대조하는 중입니다…');
  try{const r=await send('/api/mfds/match','POST');msg(`다시 대조했습니다. 공지 ${fmt(r.notices)}건으로 걸린 원내 품목 ${fmt(r.matchedItems)}개(신규 ${fmt(r.newCnt)}, 유지 ${fmt(r.keepCnt)}, 재발 ${fmt(r.reopenCnt)}, 해소 ${fmt(r.resolvedCnt)}).`,()=>drawExt());sbmsg('다시 대조했습니다.')}catch(e){setTimeout(()=>msg(e.message),50)}
}],['아니오']]);
$('#x-up').onclick=async()=>{
  const f=$('#x-up-file').files[0];if(!f){msg('올릴 제조사 변경 안내 파일(xlsx)을 골라 주세요.');return}
  const fd=new FormData();fd.append('file',f);sbmsg('올리는 중입니다…');
  try{
    const r=await send('/api/maker-changes','POST',fd);
    const pr=r.problems&&r.problems.length?'\n읽지 못한 행:\n'+r.problems.slice(0,10).join('\n'):'';
    $('#x-up-file').value='';XPICK=r.sourceFile;
    msg(`${r.sourceFile}: 안내 ${fmt(r.total)}행 중 새로 ${fmt(r.inserted)}행 저장(이미 있던 ${fmt(r.alreadyIn)}행). 병원 목록에 ${fmt(r.inHospitalList)}, 입찰 후보에 ${fmt(r.inCandidates)}, 둘 다 ${fmt(r.both)}.${pr}`,()=>drawExt());
    sbmsg('올렸습니다.');
  }catch(e){
    const pr=e.body&&e.body.problems&&e.body.problems.length?'\n'+e.body.problems.slice(0,10).join('\n'):'';
    msg(e.message+pr);sbmsg('올리지 못했습니다.');
  }
};

/* 판갱신 비교 */
/* 해마다 바뀐 양(이웃한 두 판)과 병원 영향 품목 */
function drawYearSteps(steps){
  const days=s=>Math.round((new Date(s.to.baseDate)-new Date(s.from.baseDate))/864e5);
  const sg=n=>(n>0?'+':'')+fmt(n),cv=(s,k)=>s.compare?fmt(s.compare[k]):'';
  grid($('#g-ystep'),[
    {t:'이전판',w:100,a:'c',v:s=>s.from.baseDate},{t:'신규판',w:100,a:'c',v:s=>s.to.baseDate},{t:'기간(일)',w:80,a:'r',v:days},
    {t:'이전 행 수',w:100,a:'r',v:s=>fmt(s.from.rowCount)},{t:'신규 행 수',w:100,a:'r',v:s=>fmt(s.to.rowCount)},
    {t:'행 수 증감',w:90,a:'r',v:s=>sg(s.to.rowCount-s.from.rowCount)},
    {t:'추가',w:70,a:'r',v:s=>cv(s,'added')},{t:'삭제',w:70,a:'r',v:s=>cv(s,'removed')},{t:'취소',w:70,a:'r',v:s=>cv(s,'cancelled')},
    {t:'양도양수 종료',w:100,a:'r',v:s=>cv(s,'transferEnded')},{t:'업체명 변경',w:100,a:'r',v:s=>cv(s,'companyChanged')},
    {t:'바뀐 비율',w:80,a:'r',v:s=>s.compare?s.compare.changedRatio+'%':''},{t:'영향 받은 원내 품목',w:130,a:'r',v:s=>cv(s,'hospitalAffected')},
    {t:'비교',w:90,a:'c',v:s=>s.compare?'':'비교 전',cls:s=>s.compare?'':'red'}
  ],steps,{key:s=>s.from.versionId+'-'+s.to.versionId,empty:'적재가 끝난 판이 둘 이상 있어야 합니다.',sel:s=>openAffected(s.compare?s.compare.compareId:null)});
}
async function openAffected(id){
  const grd=$('#g-aff'),cnt=$('#af-cnt'),t=$('#af-t');
  if(id==null){t.textContent='병원 영향 품목';cnt.textContent='0';grid(grd,[{t:'안내',w:600,v:r=>r}],[],{empty:'두 판을 아직 비교하지 않았습니다. 위에서 이전판·신규판을 고르고 비교를 누르세요.'});return}
  try{
    const d=await api('/api/std/compare/'+id+'/affected');
    const why=r=>[r.removed&&'새 판에서 빠짐',r.cancelled&&'취소',r.transferEnded&&'양도양수 종료',r.companyNormChanged?'업체 바뀜':r.companyChanged?'업체명 표기만 바뀜':''].filter(Boolean).join(' · ');
    const only=r=>!r.removed&&!r.cancelled&&!r.transferEnded&&!r.companyNormChanged;
    t.textContent='병원 영향 품목 ('+d.compare.fromBaseDate+' → '+d.compare.toBaseDate+')';cnt.textContent=fmt(d.items.length);
    grid(grd,[
      {t:'원내코드',w:100,v:r=>r.hospCode},{t:'성분명',w:320,v:r=>r.ingredient},{t:'규격',w:120,v:r=>r.spec||''},
      {t:'연결 보험코드',w:110,a:'c',v:r=>r.insCode||''},{t:'바뀐 점',w:300,v:why}
    ],d.items,{key:r=>r.itemId,rowCls:r=>only(r)?'ref':'',empty:'영향 받은 원내 품목이 없습니다.',dbl:r=>{$('#i-q').value=r.hospCode;PAGE=1;go('items')}});
  }catch(e){msg(e.message)}
}
async function drawImpact(){
  const opts=VERS.filter(v=>v.jobStatus==='COMPLETED').map(v=>`<option value="${v.versionId}">${v.baseDate}${v.current?' (현재)':''}</option>`).join('');
  const keepA=$('#m-a').value,keepB=$('#m-b').value,first=!$('#m-a').options.length;
  $('#m-a').innerHTML=opts;$('#m-b').innerHTML=opts;
  if(first){if($('#m-a').options.length>1)$('#m-a').selectedIndex=1}else{$('#m-a').value=keepA;$('#m-b').value=keepB}
  $('#m-note').textContent=$('#m-a').options.length<2?'비교하려면 표준코드 판이 둘 이상 필요합니다. 기준판 관리에서 다른 시점 CSV를 올려 주세요.':'';
  $('#m-go').disabled=$('#m-a').options.length<2;
  try{
    const [list,steps]=await Promise.all([api('/api/std/compare'),api('/api/std/year-steps')]);
    drawYearSteps(steps);
    grid($('#g-impact'),[
      {t:'비교한 시각',w:140,a:'c',v:c=>dt(c.createdAt)},{t:'이전판',w:100,a:'c',v:c=>c.fromBaseDate},{t:'신규판',w:100,a:'c',v:c=>c.toBaseDate},
      {t:'추가',w:70,a:'r',v:c=>fmt(c.added)},{t:'삭제',w:70,a:'r',v:c=>fmt(c.removed)},{t:'취소',w:70,a:'r',v:c=>fmt(c.cancelled)},
      {t:'양도양수 종료',w:100,a:'r',v:c=>fmt(c.transferEnded)},{t:'업체명 변경',w:100,a:'r',v:c=>fmt(c.companyChanged)},
      {t:'바뀐 코드',w:90,a:'r',v:c=>fmt(c.changedTotal)},{t:'바뀐 비율',w:80,a:'r',v:c=>c.changedRatio+'%'},{t:'영향 받은 원내 품목',w:130,a:'r',v:c=>fmt(c.hospitalAffected)}
    ],list,{empty:'아직 비교한 기록이 없습니다.',key:c=>c.compareId,sel:c=>openAffected(c.compareId)});
    const c=list[0];
    if(c)openAffected(c.compareId);else openAffected(null);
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
        {t:'구분',w:110,v:r=>JOBKIND[r.kind]||r.kind},{t:'내용',w:330,v:r=>r.detail||''},{t:'결과',w:60,a:'c',v:r=>r.ok?'성공':'실패',cls:r=>r.ok?'':'red'},
        {t:'요약',w:260,v:r=>r.summary||''},{t:'실행자',w:90,v:r=>r.actor||'자동'}],rows,{empty:'작업 기록이 없습니다.'});
    }else{
      const p=new URLSearchParams({page:LPAGE});
      const as=$('#l-act');if(as.options.length<3){try{const acts=await api('/api/audit/actions');as.insertAdjacentHTML('beforeend',acts.map(a=>`<option value="${esc(a.code)}">${esc(a.label)}</option>`).join(''))}catch(e){}}
      [['user','#l-who'],['action','#l-act'],['from','#l-from'],['to','#l-to']].forEach(([k,id])=>{const v=$(id).value.trim();if(v)p.set(k,v)});
      const d=await api('/api/audit?'+p);LPAGE=d.page;LPAGES=Math.max(1,Math.ceil(d.total/d.size));
      $('#l-cnt').textContent=fmt(d.total);$('#l-page').textContent=LPAGE+' / '+LPAGES;
      $('#l-prev').disabled=LPAGE<=1;$('#l-next').disabled=LPAGE>=LPAGES;
      grid($('#g-log'),[
        {t:'일시',w:140,a:'c',v:r=>dt(r.occurredAt)},{t:'처리자',w:90,v:r=>r.actorLogin||''},{t:'역할',w:80,a:'c',v:r=>r.roleLabel||r.actorRole||''},
        {t:'작업',w:130,v:r=>r.actionLabel||r.action},{t:'대상',w:210,v:r=>r.targetLabel||((r.targetType||'')+' '+(r.targetId||''))},{t:'내용',w:360,v:r=>r.detailText||r.detail||''}
      ],d.rows,{start:(LPAGE-1)*d.size,empty:'처리 이력이 없습니다.'});
    }
  }catch(e){msg(e.message)}
}
['l-kind','l-act','l-from','l-to'].forEach(id=>$('#'+id).addEventListener('change',()=>{LPAGE=1;drawLog()}));
['l-who'].forEach(id=>$('#'+id).addEventListener('keydown',e=>{if(e.key==='Enter'){LPAGE=1;drawLog()}}));
$('#l-prev').onclick=()=>{if(LPAGE>1){LPAGE--;drawLog()}};
$('#l-next').onclick=()=>{if(LPAGE<LPAGES){LPAGE++;drawLog()}};

/* 기준판 관리 */
const RERUNNABLE=v=>(v.jobStatus&&!['COMPLETED','STARTING','STARTED'].includes(v.jobStatus))||(v.jobStatus==null&&v.rowCount===0);
async function drawBase(){
  try{
    VERS=await api('/api/std/versions');setStd(VERS.find(v=>v.current)||null);
    grid($('#g-base'),[
      {t:'기준일',w:100,a:'c',v:v=>v.baseDate},{t:'파일',w:200,v:v=>v.fileName||''},{t:'행수',w:90,a:'r',v:v=>fmt(v.rowCount)},{t:'건너뜀',w:70,a:'r',v:v=>fmt(v.skippedCount)},
      {t:'현재판',w:70,a:'c',v:v=>v.current?'현재':'',cls:v=>v.current?'st-done':''},{t:'적재 시각',w:140,a:'c',v:v=>dt(v.loadedAt)},
      {t:'적재자',w:90,v:v=>v.loadedBy||''},{t:'상태',w:90,a:'c',v:v=>v.jobStatus?(VST[v.jobStatus]||v.jobStatus):'작업 기록 없음'},
      {t:'관리',w:150,a:'c',v:v=>'',h:v=>v.jobStatus==='COMPLETED'?(v.current?'':`<button class="b sm" data-cur="${v.versionId}">현재판으로</button>`):RERUNNABLE(v)?`<button class="b sm" data-rerun="${v.versionId}" title="실패한 곳 다음 줄부터 이어서 적재합니다">다시 실행</button>`:''}
    ],VERS,{empty:'적재된 표준코드 판이 없습니다.'});
  }catch(e){msg(e.message)}
}
$('#g-base').addEventListener('click',e=>{
  const rr=e.target.closest('button[data-rerun]');
  if(rr){const v=VERS.find(x=>String(x.versionId)===rr.dataset.rerun);
    dialog('확인',esc((v?v.baseDate:'')+' 판의 적재를 실패한 곳 다음 줄부터 이어서 다시 실행합니다. 31만 행이라 잠시 걸립니다. 계속할까요?'),[['예',async()=>{
      try{await send('/api/std/versions/'+rr.dataset.rerun+'/rerun','POST');setTimeout(()=>msg('다시 실행을 시작했습니다. 조금 뒤 조회를 눌러 상태를 확인하세요.',()=>drawBase()),50)}catch(err){setTimeout(()=>msg(err.message),50)}
    }],['아니오']]);return}
  const b=e.target.closest('button[data-cur]');if(!b)return;
  const v=VERS.find(x=>String(x.versionId)===b.dataset.cur);
  dialog('확인',esc((v?v.baseDate:'')+' 판을 현재 판으로 바꿉니다. 원내 품목의 연결과 점검이 이 판 기준으로 다시 돌아 결과가 바뀝니다. 계속할까요?'),[['예',async()=>{
    try{await send('/api/std/versions/'+b.dataset.cur+'/current','POST');sbmsg('현재판을 바꿨습니다. 자동 연결과 재점검이 이어서 돌았습니다.');drawBase()}catch(err){setTimeout(()=>msg(err.message),50)}
  }],['아니오']]);
});
$('#b-up').onclick=async()=>{
  const f=$('#b-file').files[0];if(!f){msg('올릴 CSV 파일을 골라 주세요.');return}
  const fd=new FormData();fd.append('file',f);const bd=$('#b-date').value;if(bd)fd.append('baseDate',bd);
  const curV=VERS.find(x=>x.current),n0=new Date(),today=n0.getFullYear()+'-'+String(n0.getMonth()+1).padStart(2,'0')+'-'+String(n0.getDate()).padStart(2,'0');
  // 기준일이 지금 현재판보다 늦으면 적재가 끝나는 대로 현재판이 되고 전 품목 연결·점검이 다시 돈다. 미리 알린다
  const warn=(bd&&bd>today?`<div class="red" style="margin-top:6px">기준일 ${esc(bd)}이(가) 오늘보다 늦습니다. 날짜를 다시 확인하세요.</div>`:'')+
    `<div style="margin-top:6px;color:#6B7B8F">기준일이 지금 현재판${curV?'('+esc(curV.baseDate)+')':''}보다 늦으면, 적재가 끝나는 대로 이 판이 현재판이 되고 모든 원내 품목의 자동 연결·점검이 다시 돕니다.</div>`;
  dialog('표준코드 판 올리기',`${esc(f.name)}${bd?' · 기준일 '+esc(bd):' · 기준일은 파일 이름에서 찾습니다'}`+warn,[['올리기',async()=>{
    try{const r=await send('/api/std/versions','POST',fd);setTimeout(()=>msg(r.baseDate+' 판 적재를 시작했습니다. 31만 행이라 잠시 걸립니다. 조금 뒤 조회를 눌러 상태를 확인하세요.',()=>drawBase()),50)}catch(e){setTimeout(()=>msg(e.message),50)}
  }],['아니오']]);
};

/* 설정·계정 */
const mfdsRows=mf=>mf?cols4(210)+fmRows([
      ['수집',{v:mf.enabled?'켜짐':'꺼짐(인증 키 없음)',a:'c'},'수집 일정',{v:mf.schedule||'',a:'c'}],
      ['마지막 성공',{v:mf.lastSuccess?dt(mf.lastSuccess.finishedAt||mf.lastSuccess.startedAt):'없음',a:'c'},'마지막 시도',{v:mf.lastFetch?dt(mf.lastFetch.finishedAt||mf.lastFetch.startedAt)+(mf.lastFetch.success?' · 성공':' · 실패'):'없음',a:'c'}],
      ['공급중단 공지',{v:fmt(mf.supplyCount),a:'r'},'회수·판매중지 공지',{v:fmt(mf.recallCount),a:'r'}],
      ['걸린 원내 품목(공급중단)',{v:fmt(mf.supplyItems),a:'r'},'걸린 원내 품목(회수)',{v:fmt(mf.recallItems),a:'r'}]
    ]):'<tr><td>식약처 수집 상태를 불러오지 못했습니다.</td></tr>';
async function drawSet(){
  try{
    const [st,mf,sum]=await Promise.all([api('/api/settings').catch(()=>[]),api('/api/mfds/status').catch(()=>null),api('/api/checks/summary')]);
    grid($('#g-set'),[
      {t:'항목',w:200,v:x=>x.def.label},{t:'값',w:110,a:'c',v:x=>x.value,h:x=>`<input type="number" data-k="${esc(x.def.key)}" value="${x.value}" min="${x.def.min}" max="${x.def.max}" style="width:80px;height:22px;text-align:right">`},
      {t:'단위',w:60,a:'c',v:x=>x.def.unit},{t:'허용 범위',w:110,a:'c',v:x=>x.def.min+' ~ '+x.def.max},{t:'기본값',w:70,a:'r',v:x=>x.def.defaultValue},
      {t:'바꾼 사람',w:100,v:x=>x.updatedBy||''},{t:'바꾼 시각',w:140,a:'c',v:x=>dt(x.updatedAt)},
      {t:'저장',w:80,a:'c',v:x=>'',h:x=>`<button class="b sm" data-save="${esc(x.def.key)}">저장</button>`}
    ],st,{empty:'설정을 볼 권한이 없습니다(관리자만).'});
    $('#g-mf').innerHTML=mfdsRows(mf);
    const accs=await api('/api/accounts').catch(()=>[]);
    grid($('#g-user'),[
      {t:'계정',w:110,v:a=>a.loginId},{t:'이름',w:120,v:a=>a.displayName||''},{t:'역할',w:90,a:'c',v:a=>({STAFF:'담당자',APPROVER:'승인자',ADMIN:'관리자'}[a.role]||a.role)},
      {t:'사용',w:60,a:'c',v:a=>a.enabled?'예':'아니오'},{t:'실패 횟수',w:80,a:'r',v:a=>a.failedCount},
      {t:'잠금',w:160,a:'c',v:a=>a.locked?'잠김 ('+dt(a.lockedUntil)+'까지)':'',cls:a=>a.locked?'red':''},
      {t:'관리',w:110,a:'c',v:a=>'',h:a=>a.locked||a.failedCount>0?`<button class="b sm" data-unlock="${esc(a.loginId)}">잠금 풀기</button>`:''}
    ],accs,{empty:'계정을 볼 권한이 없습니다(관리자만).'});
    grid($('#g-rules'),[{t:'코드',w:90,a:'c',v:r=>r.ruleId},{t:'점검항목',w:420,v:r=>rname(r.name)},{t:'중요도',w:70,a:'c',v:r=>({M:'필수',S:'권장'}[r.priority]||r.priority)},{t:'세는 단위',w:90,a:'c',v:r=>r.countByGroup?'그룹':'품목'},{t:'지금 대상',w:90,a:'r',v:r=>fmt(r.active)}],sum,{});
  }catch(e){msg(e.message)}
}
$('#g-user').addEventListener('click',e=>{
  const b=e.target.closest('button[data-unlock]');if(!b)return;
  dialog('확인',esc(b.dataset.unlock+' 계정의 로그인 실패 횟수와 잠금을 풉니다. 계속할까요?'),[['예',async()=>{
    try{await send('/api/accounts/'+encodeURIComponent(b.dataset.unlock)+'/unlock','POST');sbmsg(b.dataset.unlock+' 계정의 잠금을 풀었습니다.');drawSet()}catch(err){setTimeout(()=>msg(err.message),50)}
  }],['아니오']]);
});
$('#g-set').addEventListener('click',async e=>{
  const b=e.target.closest('button[data-save]');if(!b)return;
  const inp=$('#g-set input[data-k="'+b.dataset.save+'"]');
  try{await send('/api/settings','PUT',{key:b.dataset.save,value:String(inp.value)});sbmsg('설정을 저장했습니다.');drawSet()}catch(err){msg(err.message)}
});
function collectMfds(after){
  dialog('확인',esc('공공데이터포털에서 식약처 공급중단·회수 공지를 가져와 원내 품목과 맞춰 봅니다. 계속할까요?'),[['예',async()=>{
    sbmsg('식약처 공지를 수집하는 중입니다…');
    try{const r=await send('/api/mfds/collect','POST');setTimeout(()=>msg('수집했습니다. 공급중단 '+fmt(r.supplyTotal)+'건, 회수 '+fmt(r.recallTotal)+'건, 걸린 원내 품목 '+fmt(r.matchedItems)+'개.',after),50);sbmsg('수집했습니다.')}
    catch(e){setTimeout(()=>msg(e.message),50);sbmsg('수집하지 못했습니다.')}
  }],['아니오']]);
}
$('#mf-go').onclick=()=>collectMfds(drawSet);


/* 점검 정확도 */
// 측정은 몇 초 걸린다. 탭을 열 때마다 다시 재지 않고 마지막 결과를 보여 주고, [다시 재기]·[조회]를 누를 때만 잰다
let ACC=null,ACC_RUN=false;
async function drawAcc(force){
  if(ACC&&!force&&STD&&ACC.version.baseDate===STD.baseDate)return showAcc(ACC,false);
  if(ACC_RUN)return;
  ACC_RUN=true;$('#acc-go').disabled=true;
  $('#acc-sum').textContent='측정 중입니다. 가상 품목으로 점검을 직접 돌려 재므로 몇 초 걸립니다…';sbmsg('점검 정확도를 측정하는 중입니다…');
  try{
    const d=await api('/api/checks/accuracy');
    if(!d||!d.version){$('#acc-sum').textContent='표준코드 현재판이 없어 잴 수 없습니다.';return}
    ACC=d;showAcc(d,true);
  }catch(e){msg(e.message)}
  finally{ACC_RUN=false;$('#acc-go').disabled=false}
}
$('#acc-go').onclick=()=>drawAcc(true);
function showAcc(d,fresh){
  {
    $('#acc-sum').textContent=`기준판 ${d.version.baseDate} · 측정 ${dt(d.measuredAt)}`+(fresh?'':' · 앞서 잰 결과입니다. 규칙을 바꿨으면 [다시 재기]');sbmsg(fresh?'측정을 마쳤습니다.':'앞서 잰 결과입니다. 규칙을 바꿨으면 [다시 재기]를 누르세요.');
    const pc=(a,b)=>a+b?Math.round(a*1000/(a+b))/10+'%':'-';
    grid($('#g-accr'),[{t:'규칙',w:90,a:'c',v:r=>r.ruleId},{t:'정탐',w:80,a:'r',v:r=>r.tp},{t:'오탐',w:80,a:'r',v:r=>r.fp,cls:r=>r.fp?'red':''},{t:'놓침',w:80,a:'r',v:r=>r.fn,cls:r=>r.fn?'red':''},{t:'정상',w:80,a:'r',v:r=>r.tn},
      {t:'정밀도',w:90,a:'r',v:r=>pc(r.tp,r.fp)},{t:'재현율',w:90,a:'r',v:r=>pc(r.tp,r.fn)}],d.rules,{});
    grid($('#g-acci'),[{t:'코드',w:100,v:r=>r.scenario.code},{t:'가상 품목',w:380,v:r=>r.scenario.title},{t:'기대',w:140,v:r=>r.scenario.expected.join(', ')},
      {t:'검출',w:140,v:r=>r.detected.join(', ')},{t:'놓침',w:110,v:r=>r.missed.join(', '),cls:()=>'red'},{t:'잘못 걸림',w:110,v:r=>r.extra.join(', '),cls:()=>'red'}],d.items,{});
  }
}

/* 위·아래 띠 */
function setStd(std){   // std: {baseDate,rowCount}
  STD=std;
  $('#g-ver').innerHTML=std?`<option>${std.baseDate} (현재)</option>`:'<option>판 없음</option>';
  drawStatus();
}
function drawStatus(){
  $('#sb-user').textContent='사용자 : '+(ME?ME.name:'-');
  $('#sb-ver').textContent='기준판 : '+(STD?STD.baseDate:'-');
  $('#sb-open').innerHTML='미처리 : <span class="red">'+fmt(OPEN)+'</span> 건';
}
function clock(){const n=new Date(),p=x=>String(x).padStart(2,'0');
  $('#sb-clock').textContent=`${n.getFullYear()}-${p(n.getMonth()+1)}-${p(n.getDate())} ${p(n.getHours())}:${p(n.getMinutes())}`;
  $('#t-date').textContent=`${n.getFullYear()}. ${p(n.getMonth()+1)}. ${p(n.getDate())}.`}
setInterval(clock,30000);clock();

/* 도구줄 */
$('#tb-find').onclick=()=>{PAGE=1;SPAGE=1;if(cur==='acc')return drawAcc(true);draw();sbmsg('조회되었습니다.')};
$('#tb-reset').onclick=()=>{
  if(cur==='items'){['#i-q','#i-g','#i-link','#i-chk','#i-tj'].forEach(id=>{$(id).value=''});PAGE=1;drawItems();sbmsg('조건을 처음 상태로 돌렸습니다.')}
  else if(cur==='std'){$('#sd-q').value='';SPAGE=1;drawStd();sbmsg('조건을 처음 상태로 돌렸습니다.')}
  else if(cur==='review'){$('#r-st').value='OPEN';$('#r-urg').value='';$('#r-q').value='';SELR.clear();drawReview();sbmsg('조건을 처음 상태로 돌렸습니다(미처리, 우선 전체).')}
  else if(cur==='prop'){$('#p-st').value=CAN_DECIDE?'PENDING':'';$('#p-q').value='';drawProp();sbmsg('조건을 처음 상태로 돌렸습니다.')}
  else if(cur==='ext'&&$('#x-st')){$('#x-st').value='';if($('#x-file'))$('#x-file').value='';drawExt();sbmsg('조건을 처음 상태로 돌렸습니다.')}
  else sbmsg('이 화면에는 지울 조건이 없습니다.');
};
$('#tb-xls').onclick=()=>{
  const url={items:()=>'/export/items.csv?'+params(),
    review:()=>'/export/checks.csv?'+reviewParams(),
    prop:()=>'/export/changes.csv?status='+($('#p-st').value||'ALL')}[cur];
  // 승인함 CSV는 승인자·관리자만 받을 수 있다(서버 403). 담당자 '내 제안'에서 누르면 권한 없음 페이지로 넘어가 버리던 것을 막는다(12-08 QA)
  if(cur==='prop'&&!CAN_DECIDE){msg('승인함 CSV는 승인자·관리자만 내려받을 수 있습니다. 내 제안의 결과는 이 목록에서 확인하세요.');return}
  if(!url){msg('약품마스터 조회, 점검대상 관리, 승인함 화면에서 쓸 수 있습니다.');return}
  location.href=url();
  sbmsg(cur==='review'&&$('#r-q').value.trim()?'CSV를 내려받습니다. 검색어는 CSV에 반영되지 않습니다.':'지금 조건 그대로 CSV를 내려받습니다.');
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
    ME=await api('/app/me');
    IS_ADMIN=ME.roles.includes('ADMIN');
    if(IS_ADMIN){VERS=await api('/api/std/versions');setStd(VERS.find(v=>v.current)||null)}   // 그 밖의 역할은 점검현황이 현재 판을 알려 준다
    const role={ADMIN:'관리자',APPROVER:'승인자',STAFF:'담당자'}[ME.roles[0]]||'';
    $('#t-hosp').textContent=ME.hospital||'';
    $('#t-user').textContent=ME.name+(role?' ('+role+')':'');
    $('#g-ver').disabled=true;$('#g-ver').title='표준코드 판 변경은 기준판 관리에서 합니다.';
    $('#i-link').insertAdjacentHTML('beforeend',Object.entries(LINK).map(([k,t])=>`<option value="${k}">${t}</option>`).join('')+'<option value="UNLINKED">연결 전</option>');
    CAN_PROPOSE=ME.roles.some(r=>r==='STAFF'||r==='ADMIN');
    const hide=(tab,on)=>{if(!on)$('[data-s='+tab+']').style.display='none'};
    hide('year',CAN_PROPOSE);
    hide('bids',CAN_PROPOSE);                                    // 입찰 올리기·병합: 담당자·관리자
    if(!CAN_PROPOSE)$('#l-run').style.display='none';            // 자동 연결 실행: 담당자·관리자(서버도 403)
    // 승인함: 승인자·관리자는 결재, 담당자는 '내 제안'으로 내가 낸 제안의 결과·반려 사유만 본다(서버가 본인 것만 돌려줌)
    CAN_DECIDE=ME.roles.some(r=>r==='APPROVER'||r==='ADMIN');
    if(!CAN_DECIDE){const t=$('[data-s=prop]');t.textContent='내 제안';t.title='내가 낸 연결 변경 제안의 결과와 반려 사유';$('#p-st').value=''}
    ['impact','base','set'].forEach(t=>hide(t,IS_ADMIN));        // 판 비교·기준판·설정: 관리자만
    if(!IS_ADMIN)$('#l-kind option[value=job]').remove();        // 작업 기록도 관리자만
    drawStatus();
  }catch(e){msg(e.message)}
  go('home');
})();
})();
