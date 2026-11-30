'use strict';

document.querySelectorAll('form[data-confirm]').forEach((form) => {
  form.addEventListener('submit', (event) => { if (!window.confirm(form.dataset.confirm)) event.preventDefault(); });
});

const previews = [];
document.querySelectorAll('canvas.sprite-preview').forEach((canvas) => {
  const image = new Image();
  const status = canvas.parentElement.querySelector('.preview-status');
  image.onload = () => {
    const width = Number(canvas.dataset.frameWidth), height = Number(canvas.dataset.frameHeight);
    const count = Number(canvas.dataset.frameCount), fps = Number(canvas.dataset.fps);
    canvas.width = width; canvas.height = height;
    const context = canvas.getContext('2d');
    if (!context) return;
    context.imageSmoothingEnabled = false;
    const columns = image.width / width;
    const draw = (frame) => {
      context.clearRect(0, 0, width, height);
      context.drawImage(image, (frame % columns) * width, Math.floor(frame / columns) * height, width, height, 0, 0, width, height);
    };
    draw(0);
    previews.push({ draw, count, fps });
  };
  image.onerror = () => { status.textContent = '이미지를 불러오지 못했습니다.'; };
  image.src = canvas.dataset.image;
});

const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
let animation;
function tick(time) {
  for (const preview of previews) preview.draw(reducedMotion.matches ? 0 : Math.floor(time * preview.fps / 1000) % preview.count);
  animation = requestAnimationFrame(tick);
}
function run() { cancelAnimationFrame(animation); if (!document.hidden) animation = requestAnimationFrame(tick); }
document.addEventListener('visibilitychange', run);
run();
