// 목록 행 클릭 → 상세 보기 (data-href)
document.addEventListener('click', function (e) {
  if (e.target.closest('input,button,a,label,select,textarea')) return;
  var tr = e.target.closest('tr[data-href]');
  if (tr) location.href = tr.dataset.href;
});
// 처리 구분이 "후속 코드로 연결 제안"일 때만 새 보험코드 칸을 쓴다
document.querySelectorAll('select[data-kind]').forEach(function (s) {
  var f = s.form, to = f.querySelector('[name=toCode]');
  function sync() { if (to) to.disabled = s.value !== 'prop'; }
  s.addEventListener('change', sync); sync();
});
// 전체 선택
document.querySelectorAll('input[data-all]').forEach(function (c) {
  c.addEventListener('change', function () {
    document.querySelectorAll('input[name=codes][form="' + c.dataset.all + '"]').forEach(function (x) { x.checked = c.checked; });
  });
});
// 알림은 6초 뒤 사라진다
setTimeout(function () { var f = document.querySelector('.flash'); if (f) f.remove(); }, 6000);
// 실행 중인 작업이 있으면 10초마다 새로고침
if (document.querySelector('[data-refresh]')) setTimeout(function () { location.reload(); }, 10000);
// 보낸 폼의 버튼은 잠깐 막아 두 번 눌러도 한 번만 실행되게 한다 (적재처럼 오래 걸리는 작업 중복 방지)
document.querySelectorAll('form[method="post"], form[method="POST"]').forEach(function (f) {
  f.addEventListener('submit', function () {
    setTimeout(function () {
      f.querySelectorAll('button[type=submit]').forEach(function (b) { b.disabled = true; });
      var big = f.querySelector('input[type=file]');
      if (big) { var n = document.createElement('span'); n.className = 'note'; n.textContent = ' 처리 중… 창을 닫지 마세요'; f.appendChild(n); }
    }, 0);
  });
});
