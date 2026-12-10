'use strict';

document.querySelectorAll('form[data-confirm]').forEach((form) => {
  form.addEventListener('submit', (event) => { if (!window.confirm(form.dataset.confirm)) event.preventDefault(); });
});

const previews = [];
document.querySelectorAll('canvas.sprite-preview').forEach((canvas) => {
  const image = new Image();
  const status = canvas.parentElement.querySelector('.preview-status');
  image.onload = async () => {
    try {
    const width = Number(canvas.dataset.frameWidth), height = Number(canvas.dataset.frameHeight);
    const count = Number(canvas.dataset.frameCount), fps = Number(canvas.dataset.fps);
    canvas.width = width; canvas.height = height;
    const context = canvas.getContext('2d');
    if (!context) return;
    context.imageSmoothingEnabled = false;
    const columns = image.width / width;
    let start = 0;
    const draw = (frame) => {
      context.clearRect(0, 0, width, height);
      const index = start + frame;
      context.drawImage(image, (index % columns) * width, Math.floor(index / columns) * height, width, height, 0, 0, width, height);
    };
    draw(0);
    const preview = { draw, count, fps, loop: true, started: performance.now() };
    if (canvas.dataset.animationJson) {
      const response = await fetch(canvas.dataset.animationJson, { cache: 'no-store' });
      if (!response.ok) throw new Error('JSON 정보를 불러오지 못했습니다.');
      const metadata = await response.json();
      const labels = { EAT_LEFT: '왼쪽 먹기', EAT_RIGHT: '오른쪽 먹기', WALK_LEFT: '왼쪽 걷기', WALK_RIGHT: '오른쪽 걷기' };
      const directions = { SOUTH: '남', SOUTH_EAST: '남동', EAST: '동', NORTH_EAST: '북동', NORTH: '북', NORTH_WEST: '북서', WEST: '서', SOUTH_WEST: '남서' };
      const clips = Object.entries(metadata.animations).map(([key, clip]) => ({ ...clip, label: labels[key], key }));
      metadata.standing.directions.forEach((direction, index) => clips.push({ row: metadata.standing.row, startColumn: metadata.standing.startColumn + index, frameCount: 1, fps: 1, loop: false, label: '정자세 · ' + directions[direction], key: direction }));
      const select = document.createElement('select');
      select.className = 'animal-clip-select'; select.setAttribute('aria-label', '동물 동작 미리보기');
      clips.forEach((clip, index) => { const option = document.createElement('option'); option.value = String(index); option.textContent = clip.label; select.append(option); });
      select.value = String(clips.findIndex(clip => clip.key === 'WALK_RIGHT'));
      const change = () => {
        const clip = clips[Number(select.value)];
        start = clip.row * columns + clip.startColumn;
        preview.count = clip.frameCount; preview.fps = clip.fps; preview.loop = clip.loop;
        preview.started = performance.now(); draw(0);
      };
      select.addEventListener('change', change);
      const replay = document.createElement('button'); replay.type = 'button'; replay.textContent = '다시 재생';
      replay.addEventListener('click', () => { preview.started = performance.now(); });
      canvas.parentElement.append(select, replay); change();
    }
    previews.push(preview);
    } catch (error) { if (status) status.textContent = error.message || '미리보기를 불러오지 못했습니다.'; }
  };
  image.onerror = () => { status.textContent = '이미지를 불러오지 못했습니다.'; };
  image.src = canvas.dataset.image;
});

const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
let animation;
function tick(time) {
  for (const preview of previews) {
    const frame = Math.max(0, Math.floor((time - preview.started) * preview.fps / 1000));
    preview.draw(reducedMotion.matches ? 0 : preview.loop ? frame % preview.count : Math.min(frame, preview.count - 1));
  }
  animation = requestAnimationFrame(tick);
}
function run() { cancelAnimationFrame(animation); if (!document.hidden) animation = requestAnimationFrame(tick); }
document.addEventListener('visibilitychange', run);
run();

let adminToastTimer;
function showAdminToast(message) {
  let toast = document.querySelector('[data-admin-toast]');
  if (!toast) {
    toast = document.createElement('div');
    toast.className = 'admin-toast'; toast.dataset.adminToast = '';
    toast.setAttribute('role', 'status'); toast.setAttribute('aria-live', 'polite');
    document.body.append(toast);
  }
  toast.textContent = message; toast.hidden = false;
  window.clearTimeout(adminToastTimer);
  adminToastTimer = window.setTimeout(() => { toast.hidden = true; }, 5000);
}
document.querySelectorAll('[data-admin-toast]').forEach(toast => showAdminToast(toast.textContent));

document.querySelectorAll('form[data-bulk-assets]').forEach(form => {
  const input = form.querySelector('input[type=file]');
  const list = form.querySelector('.bulk-asset-preview');
  const itemLabel = form.dataset.itemLabel;
  const submit = form.querySelector('button[type=submit]');
  let urls = [], pending = false;
  const clearUrls = () => { urls.forEach(url => URL.revokeObjectURL(url)); urls = []; };
  input.addEventListener('change', () => {
    clearUrls(); list.replaceChildren();
    const files = Array.from(input.files);
    submit.textContent = files.length ? `${files.length}개 ${itemLabel} 등록` : `선택한 ${itemLabel} 등록`;
    for (const file of files.slice(0, 50)) {
      const row = document.createElement('li'), name = document.createElement('span');
      name.textContent = file.name.replace(/\.png$/i, '');
      if (file.type === 'image/png' || /\.png$/i.test(file.name)) {
        const img = document.createElement('img'); img.alt = '';
        img.src = URL.createObjectURL(file); urls.push(img.src); row.append(img);
      }
      row.append(name); list.append(row);
    }
  });
  form.addEventListener('submit', event => {
    const files = Array.from(input.files);
    if (pending) { event.preventDefault(); return; }
    if (!files.length || files.length > 50 || files.reduce((total, file) => total + file.size, 0) > 8 * 1024 * 1024) {
      event.preventDefault(); showAdminToast('PNG 파일을 1~50개, 전체 8MB 이하로 선택해주세요.'); return;
    }
    pending = true; submit.disabled = true; submit.textContent = '등록 중…';
  });
  window.addEventListener('pagehide', clearUrls);
  window.addEventListener('pageshow', event => {
    pending = false; submit.disabled = false;
    submit.textContent = input.files.length ? `${input.files.length}개 ${itemLabel} 등록` : `선택한 ${itemLabel} 등록`;
    if (event.persisted) input.dispatchEvent(new Event('change'));
  });
});

document.querySelectorAll('form[data-bulk-animals]').forEach(form => {
  const input = form.querySelector('input[type=file]');
  const selection = form.querySelector('.bulk-animal-selection');
  const body = selection.querySelector('tbody');
  const submit = form.querySelector('button[type=submit]');
  const children = form.dataset.children === 'true';
  const probabilities = new Map();
  let pairs = new Map(), problems = [], urls = [], pending = false;
  const clearUrls = () => { urls.forEach(url => URL.revokeObjectURL(url)); urls = []; };
  const render = () => {
    body.querySelectorAll('input[data-animal-name]').forEach(field => probabilities.set(field.dataset.animalName, field.value));
    clearUrls(); body.replaceChildren(); pairs = new Map(); problems = [];
    for (const file of Array.from(input.files)) {
      const dot = file.name.lastIndexOf('.'), extension = file.name.slice(dot + 1).toLowerCase();
      const name = file.name.slice(0, dot).trim();
      if (dot < 1 || !['png', 'json'].includes(extension) || !name || name.length > 80) {
        problems.push('이름이 1~80자인 PNG·JSON 파일을 선택해주세요.'); continue;
      }
      if (!pairs.has(name)) pairs.set(name, {});
      const pair = pairs.get(name);
      if (pair[extension]) problems.push(`${name}: 같은 종류의 파일이 중복됐어요.`);
      pair[extension] = file;
    }
    for (const [name, pair] of Array.from(pairs).slice(0, 50)) {
      const row = document.createElement('tr'), title = document.createElement('td'), files = document.createElement('td');
      if (pair.png) {
        const img = document.createElement('img'); img.alt = '';
        img.src = URL.createObjectURL(pair.png); urls.push(img.src); title.append(img);
      }
      const label = document.createElement('strong'); label.textContent = name; title.append(label);
      files.textContent = [pair.png ? pair.png.name : 'PNG 미선택', pair.json ? pair.json.name : 'JSON 미선택'].join(' · ');
      row.append(title, files);
      if (children) {
        const cell = document.createElement('td'), chance = document.createElement('input');
        chance.type = 'number'; chance.min = '0'; chance.max = '100'; chance.step = '0.01'; chance.required = true;
        chance.name = 'probability_' + name; chance.dataset.animalName = name;
        chance.setAttribute('aria-label', `${name} 성장 확률 (%)`); chance.value = probabilities.get(name) ?? '0';
        cell.append(chance); row.append(cell);
      }
      body.append(row);
    }
    selection.hidden = !pairs.size;
    submit.textContent = pairs.size ? `${pairs.size}종 동물 등록` : '선택한 동물 등록';
  };
  input.addEventListener('change', render);
  form.addEventListener('submit', event => {
    if (pending) { event.preventDefault(); return; }
    const files = Array.from(input.files);
    let problem = problems[0];
    if (!pairs.size || pairs.size > 50 || files.length > 100 || files.reduce((sum, file) => sum + file.size, 0) > 8 * 1024 * 1024)
      problem = 'PNG·JSON을 최대 50쌍, 전체 8MB 이하로 선택해주세요.';
    for (const [name, pair] of pairs) {
      if (!pair.png || !pair.json) { problem = `${name}: 같은 이름의 PNG와 JSON을 함께 선택해주세요.`; break; }
    }
    if (problem) { event.preventDefault(); showAdminToast(problem); return; }
    pending = true; submit.disabled = true; submit.textContent = '등록 중…';
  });
  window.addEventListener('pagehide', clearUrls);
  window.addEventListener('pageshow', event => { pending = false; submit.disabled = false; if (event.persisted) render(); });
});
