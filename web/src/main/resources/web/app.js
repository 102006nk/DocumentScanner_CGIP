/**
 * Document Scanner - Chrome Web Studio Client Logic
 */

const state = {
    originalImg: null,
    scannedImgSrc: null,
    corners: null, // { tl, tr, br, bl }
    origWidth: 0,
    origHeight: 0,
    activeCorner: null,
    dragStart: { x: 0, y: 0 },
    isPanning: false,
    panStart: { x: 0, y: 0 },
    // Canvas transform
    scale: 1.0,
    panX: 0,
    panY: 0,
    // Scanned View transform
    scannedScale: 1.0,
    scannedPanX: 0,
    scannedPanY: 0,
    isScannedPanning: false,
    scannedPanStart: { x: 0, y: 0 }
};

const HANDLE_RADIUS = 12;

// Elements
const origCanvas = document.getElementById('origCanvas');
const ctx = origCanvas.getContext('2d');
const origContainer = document.getElementById('origContainer');
const scannedContainer = document.getElementById('scannedContainer');
const scannedImg = document.getElementById('scannedImg');
const dropHint = document.getElementById('dropHint');
const scannedPlaceholder = document.getElementById('scannedPlaceholder');
const statusText = document.getElementById('statusText');
const timingText = document.getElementById('timingText');
const hardwareBadge = document.getElementById('hardwareBadge');
const statusSpinner = document.getElementById('statusSpinner');
const origMeta = document.getElementById('origMeta');
const scannedMeta = document.getElementById('scannedMeta');
const sampleSelect = document.getElementById('sampleSelect');
const fileInput = document.getElementById('fileInput');

const btnAutoDetect = document.getElementById('btnAutoDetect');
const btnRescan = document.getElementById('btnRescan');
const btnRotateLeft = document.getElementById('btnRotateLeft');
const btnRotateRight = document.getElementById('btnRotateRight');
const btnSaveImg = document.getElementById('btnSaveImg');
const btnExportPdf = document.getElementById('btnExportPdf');
const btnFit = document.getElementById('btnFit');
const btnCurvedDewarp = document.getElementById('btnCurvedDewarp');
const btnFingerRemoval = document.getElementById('btnFingerRemoval');
const sliderSharpen = document.getElementById('sliderSharpen');
const sliderDenoise = document.getElementById('sliderDenoise');
const btnOcrExtract = document.getElementById('btnOcrExtract');
const btnOcrCopy = document.getElementById('btnOcrCopy');
const btnOcrDownload = document.getElementById('btnOcrDownload');
const ocrText = document.getElementById('ocrText');
const ocrMessage = document.getElementById('ocrMessage');
const ocrLanguage = document.getElementById('ocrLanguage');
const ocrProgress = document.getElementById('ocrProgress');
const ocrProgressText = document.getElementById('ocrProgressText');
let ocrBusy = false;
let ocrWorker = null;
let ocrWorkerPromise = null;

// Initialize
window.addEventListener('DOMContentLoaded', () => {
    checkServerStatus();
    initCanvasSize();
    initEvents();
    window.addEventListener('resize', () => {
        initCanvasSize();
        redrawOriginal();
    });
});

function initCanvasSize() {
    origCanvas.width = origContainer.clientWidth;
    origCanvas.height = origContainer.clientHeight;
}

async function checkServerStatus() {
    try {
        const res = await fetch('/api/status');
        const data = await res.json();
        if (data.gpuAccelerated) {
            hardwareBadge.textContent = '⚡ GPU Active (OpenGL 3.3 FBO)';
            hardwareBadge.style.color = '#38bdf8';
            hardwareBadge.style.borderColor = '#0284c7';
        } else {
            hardwareBadge.textContent = '⚙ CPU Fallback (OpenCV Active)';
            hardwareBadge.style.color = '#f59e0b';
            hardwareBadge.style.borderColor = '#d97706';
        }
    } catch (e) {
        hardwareBadge.textContent = 'Offline';
    }
}

function setBusy(busy, msg) {
    statusSpinner.style.display = busy ? 'inline-block' : 'none';
    if (msg) statusText.textContent = msg;
}

// === Event Listeners ===
function initEvents() {
    // Sample select
    sampleSelect.addEventListener('change', async () => {
        const sampleName = sampleSelect.value;
        if (!sampleName) return;
        setBusy(true, `Loading sample ${sampleName}...`);
        try {
            const res = await fetch('/api/load-sample', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ sampleName })
            });
            const data = await res.json();
            handleScanResponse(data);
        } catch (e) {
            alert('Failed to load sample: ' + e);
        } finally {
            setBusy(false);
        }
    });

    // File input
    fileInput.addEventListener('change', async (e) => {
        const file = e.target.files[0];
        if (file) uploadFile(file);
    });

    // Drag and drop
    window.addEventListener('dragover', (e) => e.preventDefault());
    window.addEventListener('drop', (e) => {
        e.preventDefault();
        if (e.dataTransfer.files && e.dataTransfer.files.length > 0) {
            uploadFile(e.dataTransfer.files[0]);
        }
    });

    // Auto-Detect
    btnAutoDetect.addEventListener('click', async () => {
        setBusy(true, 'Detecting document corners...');
        try {
            const res = await fetch('/api/auto-detect', { method: 'POST' });
            const data = await res.json();
            handleScanResponse(data);
        } catch (e) {
            alert('Auto-detection error: ' + e);
        } finally {
            setBusy(false);
        }
    });

    // Re-Scan
    btnRescan.addEventListener('click', async () => {
        if (!state.corners) return;
        setBusy(true, 'Re-scanning with current corners...');
        try {
            const res = await fetch('/api/scan', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ corners: state.corners })
            });
            const data = await res.json();
            handleScanResponse(data);
        } catch (e) {
            alert('Scan error: ' + e);
        } finally {
            setBusy(false);
        }
    });

    // Rotation
    btnRotateLeft.addEventListener('click', () => rotate(-90));
    btnRotateRight.addEventListener('click', () => rotate(90));

    // Filters
    document.querySelectorAll('input[name="filterMode"]').forEach(radio => {
        radio.addEventListener('change', async () => {
            const mode = radio.value;
            setBusy(true, `Applying ${mode} filter...`);
            try {
                const res = await fetch('/api/filter', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ mode })
                });
                const data = await res.json();
                handleScanResponse(data);
            } catch (e) {
                alert('Filter error: ' + e);
            } finally {
                setBusy(false);
            }
        });
    });

    // Sharpen / Denoise
    const onAdjust = debounce(async () => {
        const sharpen = parseFloat(sliderSharpen.value);
        const denoise = parseInt(sliderDenoise.value);
        setBusy(true, 'Adjusting sharpen / denoise...');
        try {
            const res = await fetch('/api/adjust', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ sharpen, denoise })
            });
            const data = await res.json();
            handleScanResponse(data);
        } catch (e) {
            alert('Adjustment error: ' + e);
        } finally {
            setBusy(false);
        }
    }, 250);

    sliderSharpen.addEventListener('input', onAdjust);
    sliderDenoise.addEventListener('input', onAdjust);

    // Save image
    btnSaveImg.addEventListener('click', () => {
        if (!state.scannedImgSrc) return;
        const a = document.createElement('a');
        a.href = state.scannedImgSrc;
        a.download = `scan_${Date.now()}.png`;
        a.click();
    });

    // Export PDF
    btnExportPdf.addEventListener('click', () => {
        window.open('/api/export/pdf', '_blank');
    });

    btnOcrExtract.addEventListener('click', extractOcrText);
    btnOcrCopy.addEventListener('click', copyOcrText);
    btnOcrDownload.addEventListener('click', downloadOcrText);
    ocrText.addEventListener('input', updateOcrOutputButtons);

    // Fit view
    btnFit.addEventListener('click', () => {
        fitOriginalView();
        resetScannedView();
    });

    // Experimental
    btnCurvedDewarp.addEventListener('click', async () => {
        const depthStr = prompt('Enter normalized curvature depth (0.01 - 0.25):', '0.08');
        if (!depthStr) return;
        const depth = parseFloat(depthStr) || 0.08;
        setBusy(true, 'Dewarping curved page...');
        try {
            const res = await fetch('/api/curved-dewarp', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ depth })
            });
            const data = await res.json();
            handleScanResponse(data);
        } catch (e) {
            alert('Dewarp error: ' + e);
        } finally {
            setBusy(false);
        }
    });

    btnFingerRemoval.addEventListener('click', async () => {
        setBusy(true, 'Removing finger occlusion via inpainting...');
        try {
            const res = await fetch('/api/finger-removal', { method: 'POST' });
            const data = await res.json();
            handleScanResponse(data);
        } catch (e) {
            alert('Finger removal error: ' + e);
        } finally {
            setBusy(false);
        }
    });

    initCanvasInteractions();
    initScannedInteractions();
}

async function rotate(degrees) {
    setBusy(true, `Rotating ${degrees}°...`);
    try {
        const res = await fetch('/api/rotate', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ degrees })
        });
        const data = await res.json();
        handleScanResponse(data);
    } catch (e) {
        alert('Rotate error: ' + e);
    } finally {
        setBusy(false);
    }
}

function uploadFile(file) {
    const reader = new FileReader();
    reader.onload = async (e) => {
        const base64 = e.target.result;
        setBusy(true, `Uploading ${file.name}...`);
        try {
            const res = await fetch('/api/upload', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ data: base64, filename: file.name })
            });
            const data = await res.json();
            handleScanResponse(data);
        } catch (err) {
            alert('Upload failed: ' + err);
        } finally {
            setBusy(false);
        }
    };
    reader.readAsDataURL(file);
}

async function extractOcrText() {
    if (!state.scannedImgSrc || ocrBusy) return;

    ocrBusy = true;
    btnOcrExtract.disabled = true;
    ocrProgress.value = 0;
    ocrProgressText.textContent = 'Preparing image...';
    setOcrMessage('Preparing image for offline OCR...', '');
    setBusy(true, 'Extracting text in your browser...');
    let completed = false;
    try {
        const imageResponse = await fetch(state.scannedImgSrc);
        if (!imageResponse.ok) throw new Error('Could not read the scanned image.');
        const imageBlob = await imageResponse.blob();
        const canvas = await preprocessOcrImage(imageBlob);
        const worker = await getOcrWorker(ocrLanguage.value);
        const { data } = await worker.recognize(canvas);
        ocrText.value = data.text || '';
        ocrText.disabled = false;
        setOcrMessage(ocrText.value ? 'Text extracted. You can edit, copy, or download it.' : 'No text was detected.', '');
        ocrProgress.value = 1;
        ocrProgressText.textContent = 'Complete';
        completed = true;
    } catch (error) {
        if (ocrWorker) {
            await ocrWorker.terminate();
            ocrWorker = null;
        }
        ocrWorkerPromise = null;
        ocrProgress.value = 0;
        ocrProgressText.textContent = 'Failed';
        setOcrMessage(error.message || 'OCR failed. Check the local Tesseract.js assets and language data.', 'error');
    } finally {
        ocrBusy = false;
        btnOcrExtract.disabled = !state.scannedImgSrc;
        updateOcrOutputButtons();
        setBusy(false, completed ? 'OCR completed.' : 'OCR failed.');
    }
}

async function getOcrWorker(language) {
    if (ocrWorker) return ocrWorker;
    if (!window.Tesseract) {
        throw new Error('The local Tesseract.js library could not be loaded.');
    }
    if (!ocrWorkerPromise) {
        ocrWorkerPromise = window.Tesseract.createWorker(language, 1, {
            workerPath: '/vendor/tesseract/worker.min.js',
            corePath: '/vendor/tesseract/core/tesseract-core-lstm.wasm.js',
            langPath: '/vendor/tesseract/lang',
            gzip: false,
            logger: ({ status, progress }) => {
                if (Number.isFinite(progress)) {
                    ocrProgress.value = Math.max(0, Math.min(1, progress));
                    ocrProgressText.textContent = `${status || 'Loading OCR'} ${Math.round(progress * 100)}%`;
                } else if (status) {
                    ocrProgressText.textContent = status;
                }
                if (status) setOcrMessage(status, '');
            }
        }).then(worker => {
            ocrWorker = worker;
            return worker;
        }).finally(() => {
            ocrWorkerPromise = null;
        });
    }
    return ocrWorkerPromise;
}

async function preprocessOcrImage(blob) {
    const imageUrl = URL.createObjectURL(blob);
    try {
        const image = new Image();
        image.src = imageUrl;
        await image.decode();
        const width = image.naturalWidth;
        const height = image.naturalHeight;
        if (!width || !height || width * height > 40000000) {
            throw new Error('Image dimensions are invalid or too large for browser OCR.');
        }

        const scale = Math.min(3, 3000 / Math.max(width, height));
        const canvas = document.createElement('canvas');
        canvas.width = Math.max(1, Math.round(width * scale));
        canvas.height = Math.max(1, Math.round(height * scale));
        const context = canvas.getContext('2d');
        if (!context) throw new Error('Could not prepare the image for OCR.');
        context.filter = 'grayscale(1)';
        context.imageSmoothingEnabled = true;
        context.imageSmoothingQuality = 'high';
        context.drawImage(image, 0, 0, canvas.width, canvas.height);
        return canvas;
    } finally {
        URL.revokeObjectURL(imageUrl);
    }
}

window.addEventListener('beforeunload', () => {
    if (ocrWorker) ocrWorker.terminate();
});

async function copyOcrText() {
    try {
        await navigator.clipboard.writeText(ocrText.value);
        setOcrMessage('Text copied to clipboard.', '');
    } catch (error) {
        setOcrMessage(`Could not copy text: ${error.message}`, 'error');
    }
}

function downloadOcrText() {
    const blob = new Blob([ocrText.value], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `ocr_text_${Date.now()}.txt`;
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    setOcrMessage('Text file downloaded.', '');
}

function updateOcrOutputButtons() {
    const hasText = ocrText.value.trim().length > 0;
    btnOcrCopy.disabled = !hasText;
    btnOcrDownload.disabled = !hasText;
}

function setOcrMessage(message, type) {
    ocrMessage.textContent = message;
    ocrMessage.classList.toggle('error', type === 'error');
}

// === Response Handler ===
function handleScanResponse(data) {
    if (!data.success) {
        alert(data.error || 'Operation failed');
        return;
    }

    statusText.textContent = data.statusMessage || 'Complete';
    timingText.textContent = `${data.processingTimeMs} ms`;

    // Load original image
    if (data.originalImage) {
        const img = new Image();
        img.onload = () => {
            state.originalImg = img;
            state.origWidth = data.originalWidth;
            state.origHeight = data.originalHeight;
            state.corners = data.corners;

            dropHint.style.display = 'none';
            origMeta.textContent = `${data.originalWidth}x${data.originalHeight} px`;

            fitOriginalView();
            redrawOriginal();
            enableControls(true);
        };
        img.src = data.originalImage;
    }

    // Load scanned image
    if (data.scannedImage) {
        state.scannedImgSrc = data.scannedImage;
        scannedImg.src = data.scannedImage;
        scannedImg.style.display = 'block';
        scannedPlaceholder.style.display = 'none';
        scannedMeta.textContent = `${data.scannedWidth}x${data.scannedHeight} px`;
        resetScannedView();
        ocrText.value = '';
        ocrText.disabled = false;
        ocrProgress.value = 0;
        ocrProgressText.textContent = 'Ready';
        btnOcrExtract.disabled = false;
        setOcrMessage('Scanned output ready. Select Extract Text to run offline OCR.', '');
        updateOcrOutputButtons();
    }
}

function enableControls(enable) {
    btnAutoDetect.disabled = !enable;
    btnRescan.disabled = !enable;
    btnRotateLeft.disabled = !enable;
    btnRotateRight.disabled = !enable;
    btnSaveImg.disabled = !enable;
    btnExportPdf.disabled = !enable;
    btnCurvedDewarp.disabled = !enable;
    btnFingerRemoval.disabled = !enable;
}

// === Canvas Drawing & Corner Handle Dragging ===
function fitOriginalView() {
    if (!state.originalImg) return;
    const cw = origCanvas.width;
    const ch = origCanvas.height;
    const iw = state.origWidth;
    const ih = state.origHeight;

    const fitScale = Math.min((cw * 0.9) / iw, (ch * 0.9) / ih);
    state.scale = fitScale;
    state.panX = (cw - iw * fitScale) / 2;
    state.panY = (ch - ih * fitScale) / 2;
}

function imgToCanvas(x, y) {
    return {
        x: x * state.scale + state.panX,
        y: y * state.scale + state.panY
    };
}

function canvasToImg(cx, cy) {
    return {
        x: (cx - state.panX) / state.scale,
        y: (cy - state.panY) / state.scale
    };
}

function redrawOriginal() {
    ctx.clearRect(0, 0, origCanvas.width, origCanvas.height);
    if (!state.originalImg) return;

    // Draw original image transformed
    ctx.drawImage(
        state.originalImg,
        state.panX, state.panY,
        state.origWidth * state.scale,
        state.origHeight * state.scale
    );

    if (!state.corners) return;

    const tl = imgToCanvas(state.corners.tl.x, state.corners.tl.y);
    const tr = imgToCanvas(state.corners.tr.x, state.corners.tr.y);
    const br = imgToCanvas(state.corners.br.x, state.corners.br.y);
    const bl = imgToCanvas(state.corners.bl.x, state.corners.bl.y);

    // Draw translucent polygon fill
    ctx.fillStyle = 'rgba(0, 229, 255, 0.18)';
    ctx.beginPath();
    ctx.moveTo(tl.x, tl.y);
    ctx.lineTo(tr.x, tr.y);
    ctx.lineTo(br.x, br.y);
    ctx.lineTo(bl.x, bl.y);
    ctx.closePath();
    ctx.fill();

    // Draw boundary dashed lines
    ctx.strokeStyle = '#00e5ff';
    ctx.lineWidth = 2.5;
    ctx.setLineDash([8, 5]);
    ctx.stroke();
    ctx.setLineDash([]);

    // Draw 4 handles
    drawHandle(tl, 'TL');
    drawHandle(tr, 'TR');
    drawHandle(br, 'BR');
    drawHandle(bl, 'BL');
}

function drawHandle(pt, label) {
    // Outer circle
    ctx.shadowColor = '#00e5ff';
    ctx.shadowBlur = 12;
    ctx.fillStyle = '#141419';
    ctx.strokeStyle = '#00e5ff';
    ctx.lineWidth = 2.5;

    ctx.beginPath();
    ctx.arc(pt.x, pt.y, HANDLE_RADIUS, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();

    // Inner center dot
    ctx.shadowBlur = 0;
    ctx.fillStyle = '#00e5ff';
    ctx.beginPath();
    ctx.arc(pt.x, pt.y, 3, 0, Math.PI * 2);
    ctx.fill();

    // Badge label
    ctx.fillStyle = '#ffffff';
    ctx.font = 'bold 9px sans-serif';
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    ctx.fillText(label, pt.x, pt.y - 18);
}

function getHitCorner(cx, cy) {
    if (!state.corners) return null;
    const corners = ['tl', 'tr', 'br', 'bl'];
    for (const key of corners) {
        const pt = imgToCanvas(state.corners[key].x, state.corners[key].y);
        const dist = Math.hypot(cx - pt.x, cy - pt.y);
        if (dist <= HANDLE_RADIUS + 6) {
            return key;
        }
    }
    return null;
}

function initCanvasInteractions() {
    origCanvas.addEventListener('mousedown', (e) => {
        const rect = origCanvas.getBoundingClientRect();
        const mouseX = e.clientX - rect.left;
        const mouseY = e.clientY - rect.top;

        const hit = getHitCorner(mouseX, mouseY);
        if (hit) {
            state.activeCorner = hit;
        } else {
            state.isPanning = true;
            state.panStart = { x: e.clientX - state.panX, y: e.clientY - state.panY };
        }
    });

    window.addEventListener('mousemove', (e) => {
        const rect = origCanvas.getBoundingClientRect();
        const mouseX = e.clientX - rect.left;
        const mouseY = e.clientY - rect.top;

        if (state.activeCorner && state.corners) {
            const imgPt = canvasToImg(mouseX, mouseY);
            // Clamp to image dimensions
            state.corners[state.activeCorner].x = Math.max(0, Math.min(state.origWidth, imgPt.x));
            state.corners[state.activeCorner].y = Math.max(0, Math.min(state.origHeight, imgPt.y));
            redrawOriginal();
        } else if (state.isPanning) {
            state.panX = e.clientX - state.panStart.x;
            state.panY = e.clientY - state.panStart.y;
            redrawOriginal();
        } else {
            // Hover cursor
            const hit = getHitCorner(mouseX, mouseY);
            origCanvas.style.cursor = hit ? 'crosshair' : 'default';
        }
    });

    window.addEventListener('mouseup', () => {
        state.activeCorner = null;
        state.isPanning = false;
    });

    // Zoom on wheel
    origCanvas.addEventListener('wheel', (e) => {
        e.preventDefault();
        if (!state.originalImg) return;

        const rect = origCanvas.getBoundingClientRect();
        const mouseX = e.clientX - rect.left;
        const mouseY = e.clientY - rect.top;

        const zoomFactor = e.deltaY < 0 ? 1.15 : 1 / 1.15;
        const newScale = Math.max(0.05, Math.min(20, state.scale * zoomFactor));

        if (newScale !== state.scale) {
            state.panX = mouseX - (mouseX - state.panX) * (newScale / state.scale);
            state.panY = mouseY - (mouseY - state.panY) * (newScale / state.scale);
            state.scale = newScale;
            redrawOriginal();
        }
    });
}

// === Scanned Image Pan & Zoom ===
function resetScannedView() {
    state.scannedScale = 1.0;
    state.scannedPanX = 0;
    state.scannedPanY = 0;
    applyScannedTransform();
}

function applyScannedTransform() {
    scannedImg.style.transform = `translate(${state.scannedPanX}px, ${state.scannedPanY}px) scale(${state.scannedScale})`;
}

function initScannedInteractions() {
    scannedContainer.addEventListener('mousedown', (e) => {
        state.isScannedPanning = true;
        state.scannedPanStart = { x: e.clientX - state.scannedPanX, y: e.clientY - state.scannedPanY };
    });

    window.addEventListener('mousemove', (e) => {
        if (state.isScannedPanning) {
            state.scannedPanX = e.clientX - state.scannedPanStart.x;
            state.scannedPanY = e.clientY - state.scannedPanStart.y;
            applyScannedTransform();
        }
    });

    window.addEventListener('mouseup', () => {
        state.isScannedPanning = false;
    });

    scannedContainer.addEventListener('wheel', (e) => {
        e.preventDefault();
        const zoomFactor = e.deltaY < 0 ? 1.15 : 1 / 1.15;
        state.scannedScale = Math.max(0.1, Math.min(15, state.scannedScale * zoomFactor));
        applyScannedTransform();
    });

    scannedContainer.addEventListener('dblclick', () => {
        resetScannedView();
    });
}

function debounce(func, wait) {
    let timeout;
    return function (...args) {
        clearTimeout(timeout);
        timeout = setTimeout(() => func.apply(this, args), wait);
    };
}
