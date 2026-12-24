(function () {
  if (!window.Native) return;

  var css = '.gear{margin-left:auto;width:40px;height:40px;border:1px solid #222b38;background:#151b24;color:#94a1b3;'
    + 'border-radius:11px;font-size:17px;line-height:1;cursor:pointer}'
    + '.gear:active{background:#1c2431}'
    + '.setp{font-size:12.5px;color:#7d8798;line-height:1.7;margin:0}'
    + '.setp b{color:#2ee6c0;font-weight:600}'
    + '.sethint{font-size:11.5px;color:#5f6a7c;line-height:1.7;margin:10px 0 0}';
  var st = document.createElement('style');
  st.textContent = css;
  document.head.appendChild(st);

  var head = document.querySelector('.head');
  var gear = document.createElement('button');
  gear.className = 'gear';
  gear.textContent = '⚙';
  head.appendChild(gear);

  var mask = document.createElement('div');
  mask.className = 'mask';
  mask.innerHTML = '<div class="dlg">'
    + '<h3>下载保存位置</h3>'
    + '<p class="setp" id="setPath">当前：应用内（默认）</p>'
    + '<div class="row" style="margin:12px 0 0">'
    + '<button class="btn" id="pickDir">选择文件夹</button>'
    + '<button class="btn ghost" id="resetDir" style="flex:.62">恢复默认</button>'
    + '</div>'
    + '<div class="row" style="margin:8px 0 0"><button class="btn ghost" id="closeSet">关闭</button></div>'
    + '<p class="sethint">选了文件夹后，下载的歌会在那里再存一份，应用内也保留一份用于离线播放。导入的音乐始终存在应用内。</p>'
    + '</div>';
  document.body.appendChild(mask);

  function refresh(tip) {
    var n = '';
    try { n = Native.folder() || ''; } catch (e) { n = ''; }
    document.getElementById('setPath').innerHTML = '当前：<b>' + (n ? n : '应用内（默认）') + '</b>';
    if (tip && typeof window.toast === 'function') window.toast(tip);
  }

  gear.onclick = function () { refresh(); mask.classList.add('on'); };
  document.getElementById('closeSet').onclick = function () { mask.classList.remove('on'); };
  document.getElementById('pickDir').onclick = function () { Native.chooseFolder(); };
  document.getElementById('resetDir').onclick = function () { Native.resetFolder(); refresh('已恢复：应用内'); };

  window.onFolderChanged = function (name) { refresh('保存位置：' + (name || '应用内')); };

  refresh();
})();
