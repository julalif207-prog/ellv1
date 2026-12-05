(function () {
  const state = {
    x: 20.0,
    y: 20.0,
    accel: 1.2,
    power: 90,
    size: 68,
    opacity: 0.85,
    visible: false,
    locked: false
  };

  function bridge() {
    return window.Ellv1Native || null;
  }

  function loadSavedState() {
    const b = bridge();
    if (!b || !b.getInitialState) return;
    try {
      const saved = JSON.parse(b.getInitialState());
      state.x = Number(saved.x ?? state.x);
      state.y = Number(saved.y ?? state.y);
      state.accel = Number(saved.accel ?? state.accel);
      state.power = Number(saved.power ?? state.power);
      state.size = Number(saved.size ?? state.size);
      state.opacity = Number(saved.opacity ?? state.opacity);
      state.visible = Boolean(saved.visible);
      state.locked = Boolean(saved.locked);
    } catch (_) {}
  }

  function renderUI() {
    document.getElementById("rangeX").value = state.x;
    document.getElementById("rangeY").value = state.y;
    document.getElementById("rangeAccel").value = state.accel;
    document.getElementById("valX").textContent = state.x.toFixed(1);
    document.getElementById("valY").textContent = state.y.toFixed(1);
    document.getElementById("valAccel").textContent = state.accel.toFixed(1);

    document.getElementById("rangePower").value = state.power;
    document.getElementById("rangeSize").value = state.size;
    document.getElementById("rangeOpacity").value = state.opacity;
    document.getElementById("valPower").textContent = state.power + "%";
    document.getElementById("valSize").textContent = state.size + "px";
    document.getElementById("valOpacity").textContent = state.opacity.toFixed(2);

    const toggleBtn = document.getElementById("btnToggleDrag");
    toggleBtn.textContent = state.visible ? "Tombol Drag: ON" : "Tombol Drag: OFF";
    toggleBtn.classList.toggle("on", state.visible);

    const lockBtn = document.getElementById("btnLockDrag");
    lockBtn.textContent = state.locked ? "Posisi: KUNCI" : "Posisi: GESER";
    lockBtn.classList.toggle("on", state.locked);
  }

  function pushSensi() {
    renderUI();
    const b = bridge();
    if (b && b.updateSensitivity) {
      b.updateSensitivity(state.x, state.y, state.accel);
    }
  }

  function pushDrag() {
    renderUI();
    const b = bridge();
    if (b && b.updateDragConfig) {
      b.updateDragConfig(state.power, state.size, state.opacity);
    }
  }

  document.querySelectorAll(".tab-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll(".tab-btn").forEach((t) => t.classList.remove("active"));
      document.querySelectorAll(".section").forEach((s) => s.classList.remove("active"));
      btn.classList.add("active");
      document.getElementById("tab-" + btn.dataset.tab).classList.add("active");
    });
  });

  document.getElementById("rangeX").addEventListener("input", (e) => {
    state.x = parseFloat(e.target.value);
    pushSensi();
  });
  document.getElementById("rangeY").addEventListener("input", (e) => {
    state.y = parseFloat(e.target.value);
    pushSensi();
  });
  document.getElementById("rangeAccel").addEventListener("input", (e) => {
    state.accel = parseFloat(e.target.value);
    pushSensi();
  });

  document.getElementById("rangePower").addEventListener("input", (e) => {
    state.power = parseInt(e.target.value, 10);
    pushDrag();
  });
  document.getElementById("rangeSize").addEventListener("input", (e) => {
    state.size = parseInt(e.target.value, 10);
    pushDrag();
  });
  document.getElementById("rangeOpacity").addEventListener("input", (e) => {
    state.opacity = parseFloat(e.target.value);
    pushDrag();
  });

  document.getElementById("btnToggleDrag").addEventListener("click", () => {
    state.visible = !state.visible;
    renderUI();
    const b = bridge();
    if (b && b.setDragButtonVisible) b.setDragButtonVisible(state.visible);
  });

  document.getElementById("btnLockDrag").addEventListener("click", () => {
    state.locked = !state.locked;
    renderUI();
    const b = bridge();
    if (b && b.setDragButtonLocked) b.setDragButtonLocked(state.locked);
  });

  document.getElementById("btnTestDrag").addEventListener("click", () => {
    const b = bridge();
    if (b && b.triggerAutoDragFromPanel) b.triggerAutoDragFromPanel();
  });

  const header = document.getElementById("dragHeader");
  let lastX = 0, lastY = 0, draggingPanel = false;
  header.addEventListener("pointerdown", (e) => {
    if (e.target.tagName === "BUTTON") return;
    draggingPanel = true;
    lastX = e.screenX;
    lastY = e.screenY;
  });
  window.addEventListener("pointermove", (e) => {
    if (!draggingPanel) return;
    const dx = Math.round(e.screenX - lastX);
    const dy = Math.round(e.screenY - lastY);
    lastX = e.screenX;
    lastY = e.screenY;
    const b = bridge();
    if (b && b.movePanel) b.movePanel(dx, dy);
  });
  window.addEventListener("pointerup", () => {
    draggingPanel = false;
  });

  document.getElementById("btnMinimize").addEventListener("click", () => {
    const b = bridge();
    if (b && b.minimize) b.minimize();
  });
  document.getElementById("btnClose").addEventListener("click", () => {
    const b = bridge();
    if (b && b.stopOverlay) b.stopOverlay();
  });

  loadSavedState();
  renderUI();
})();
        
