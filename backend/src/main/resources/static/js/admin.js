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
