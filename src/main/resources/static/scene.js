// Keep the television, deck, furniture and decorations in a single design coordinate system.
(() => {
  const viewport = document.querySelector('.scene-viewport');
  const scene = viewport?.querySelector('.entertainment-center');
  if (!scene) return;
  const DESIGN_WIDTH = 940;
  let frame = 0;
  function fitScene() {
    const scale = Math.min(1, viewport.clientWidth / DESIGN_WIDTH);
    scene.style.setProperty('--scene-scale', String(scale));
    viewport.style.height = `${Math.ceil(scene.offsetHeight * scale)}px`;
    viewport.dataset.scaled = '';
  }
  function scheduleFit() {
    if (frame) return;
    frame = requestAnimationFrame(() => { frame = 0; fitScene(); });
  }
  fitScene();
  if (typeof ResizeObserver !== 'undefined') {
    const observer = new ResizeObserver(scheduleFit);
    observer.observe(viewport);
    observer.observe(scene); // Search state can hide the cabinet and change the composition height.
  }
  window.addEventListener('resize', scheduleFit);
  document.fonts?.ready.then(scheduleFit);
})();
