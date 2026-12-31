'use strict';

const $ = selector => document.querySelector(selector);
const motion = matchMedia('(prefers-reduced-motion: reduce)');

// Keep both files linked directly, even when JavaScript is disabled.
const platforms = [...document.querySelectorAll('.switch button')];
function showGuide(platform) {
  for (const button of platforms) {
    const id = button.getAttribute('aria-controls');
    button.setAttribute('aria-pressed', id === platform);
    document.getElementById(id).hidden = id !== platform;
  }
}
const onAndroid = /android/i.test(navigator.userAgent);
if (onAndroid) $('#downloads').prepend($('[data-platform="android"]'));
showGuide(onAndroid ? 'android' : 'windows');
$('.switch').hidden = false;
for (const button of platforms) {
  button.addEventListener('click', () => showGuide(button.getAttribute('aria-controls')));
}
for (const link of document.querySelectorAll('.download')) {
  link.addEventListener('click', () => showGuide(link.dataset.platform));
}

const menu = $('.menu');
const nav = $('#navigation');
menu.hidden = false;
function toggleMenu(open) {
  menu.setAttribute('aria-expanded', open);
  menu.querySelector('use').setAttribute('href', `assets/icons.svg#${open ? 'close' : 'menu'}`);
}
menu.addEventListener('click', () => {
  toggleMenu(menu.getAttribute('aria-expanded') !== 'true');
});
document.addEventListener('click', event => {
  if (!menu.contains(event.target)) toggleMenu(false);
});
document.addEventListener('keydown', event => {
  if (event.key === 'Escape' && menu.getAttribute('aria-expanded') === 'true') {
    toggleMenu(false);
    menu.focus();
  }
});
document.addEventListener('focusin', event => {
  if (!event.target.closest('.bar')) toggleMenu(false);
});

const sections = [...nav.querySelectorAll('a')].map(link => $(link.hash));
function updateLocation() {
  const bottom = scrollY + innerHeight >= document.documentElement.scrollHeight - 2;
  let current = sections[0];
  for (const section of sections) {
    if (bottom || section.getBoundingClientRect().top <= Math.max(128, innerHeight * .32)) current = section;
  }
  const link = nav.querySelector(`[href="#${current.id}"]`);
  if (!link.hasAttribute('aria-current')) {
    nav.querySelector('[aria-current]').removeAttribute('aria-current');
    link.setAttribute('aria-current', 'location');
  }
}
window.addEventListener('scroll', updateLocation, { passive: true });
window.addEventListener('resize', updateLocation);
updateLocation();

// Native scrolling also supports touch, trackpads, and keyboard focus.
const strip = $('#images');
const pictures = [...strip.querySelectorAll('a')];
const prev = $('.arrows .prev');
const next = $('.arrows .next');
function updateArrows() {
  prev.disabled = strip.scrollLeft < 2;
  next.disabled = strip.scrollWidth - strip.clientWidth - strip.scrollLeft < 2;
}
function slide(direction) {
  const step = pictures[1].offsetLeft - pictures[0].offsetLeft;
  strip.scrollBy({ left: direction * step });
}
prev.addEventListener('click', () => slide(-1));
next.addEventListener('click', () => slide(1));
strip.addEventListener('scroll', updateArrows, { passive: true });
window.addEventListener('resize', updateArrows);
$('.arrows').hidden = false;
updateArrows();

const viewer = $('#viewer');
const photo = $('#viewer img');
let index = 0;
function display(number) {
  index = (number + pictures.length) % pictures.length;
  const picture = pictures[index];
  photo.src = picture.href;
  photo.alt = picture.querySelector('img').alt;
  $('#viewer span').textContent = picture.querySelector('span').textContent;
  $('#viewer small').textContent = `${index + 1} / ${pictures.length}`;
}
function openOnClick(link, dialog, prepare) {
  if (!dialog.showModal) return;
  link.addEventListener('click', event => {
    if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
    event.preventDefault();
    if (prepare) prepare();
    dialog.showModal();
  });
}
openOnClick($('#show-qr'), $('#qr'));
pictures.forEach((picture, i) => openOnClick(picture, viewer, () => display(i)));
$('#viewer .prev').addEventListener('click', () => display(index - 1));
$('#viewer .next').addEventListener('click', () => display(index + 1));
viewer.addEventListener('keydown', event => {
  if (event.key === 'ArrowLeft') display(index - 1);
  if (event.key === 'ArrowRight') display(index + 1);
});
let touch;
photo.addEventListener('touchstart', event => {
  touch = event.touches.length === 1 ? event.touches[0] : null;
}, { passive: true });
photo.addEventListener('touchend', event => {
  if (!touch || event.touches.length) return;
  const dx = touch.clientX - event.changedTouches[0].clientX;
  const dy = touch.clientY - event.changedTouches[0].clientY;
  if (Math.abs(dx) > Math.max(40, Math.abs(dy))) display(index + Math.sign(dx));
}, { passive: true });
for (const dialog of document.querySelectorAll('dialog')) {
  dialog.addEventListener('click', event => {
    if (event.target !== dialog) return;
    const { left, top, right, bottom } = dialog.getBoundingClientRect();
    if (event.clientX < left || event.clientX > right || event.clientY < top || event.clientY > bottom) dialog.close();
  });
}

// The snowfall only runs while the illustration is visible.
function initSnow() {
  const canvas = $('#snowfall');
  const ctx = canvas.getContext('2d');
  const button = $('#snow');
  if (!ctx || !window.IntersectionObserver) return;
  let enabled = !motion.matches;
  try {
    if (localStorage.getItem('fxk.snow') === 'off') enabled = false;
  } catch { /* Storage is optional. */ }
  let visible = false, frame, last = 0;
  let width, height, flakes;
  function resize() {
    const ratio = Math.min(2, window.devicePixelRatio || 1);
    width = canvas.clientWidth;
    height = canvas.clientHeight;
    canvas.width = width * ratio;
    canvas.height = height * ratio;
    ctx.setTransform(ratio, 0, 0, ratio, 0, 0);
    const count = Math.min(150, Math.round(width * height / 6400));
    flakes = Array.from({ length: count }, () => ({
      x: Math.random() * width, y: Math.random() * height,
      size: .6 + Math.random() ** 2 * 1.8, phase: Math.random() * 6.28
    }));
  }
  function draw(now) {
    frame = requestAnimationFrame(draw);
    if (now - last < 32) return;
    const delta = Math.min(now - last, 80) / 1000;
    last = now;
    ctx.clearRect(0, 0, width, height);
    ctx.fillStyle = '#f1f7ff';
    for (const flake of flakes) {
      flake.y = (flake.y + (10 + flake.size * 12) * delta) % height;
      const x = flake.x + 12 * Math.sin(flake.phase + now / 1900);
      ctx.globalAlpha = Math.min(1, (height - flake.y) / 100) * (.15 + .23 * flake.size);
      ctx.beginPath();
      ctx.arc(x, flake.y, flake.size, 0, 2 * Math.PI);
      ctx.fill();
    }
  }
  function sync() {
    button.setAttribute('aria-pressed', enabled);
    button.title = enabled ? 'Выключить снег' : 'Включить снег';
    cancelAnimationFrame(frame);
    ctx.clearRect(0, 0, width, height);
    if (enabled && visible && !document.hidden) frame = requestAnimationFrame(draw);
  }
  button.addEventListener('click', () => {
    enabled = !enabled;
    try { localStorage.setItem('fxk.snow', enabled ? 'on' : 'off'); } catch { /* Session only. */ }
    sync();
  });
  motion.addEventListener('change', event => {
    if (event.matches) { enabled = false; sync(); }
  });
  document.addEventListener('visibilitychange', sync);
  window.addEventListener('resize', resize);
  resize();
  sync();
  new IntersectionObserver(([entry]) => {
    visible = entry.isIntersecting;
    sync();
  }).observe(canvas);
  button.hidden = false;
}
initSnow();
