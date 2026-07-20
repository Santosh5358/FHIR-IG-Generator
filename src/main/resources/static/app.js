const $ = (id) => document.getElementById(id);

const fileInput = $('fileInput');
const dropzone = $('dropzone');
const fileNameEl = $('fileName');
const xmlInput = $('xmlInput');
const statusEl = $('status');
const resultPanel = $('resultPanel');
const fileList = $('fileList');
const fileContent = $('fileContent').querySelector('code');
const fileContentPre = $('fileContent');
const fileEditor = $('fileEditor');
const activeFilePath = $('activeFilePath');
const fileCount = $('fileCount');
const copyBtn = $('copyBtn');
const saveBtn = $('saveBtn');
const editBar = $('editBar');
const importJsonBtn = $('importJsonBtn');
const jsonImport = $('jsonImport');
const jsonInput = $('jsonInput');
const convertJsonBtn = $('convertJsonBtn');
const cancelJsonBtn = $('cancelJsonBtn');

const previewSitePanel = $('previewSitePanel');
const sitePreview = $('sitePreview');
const refreshPreviewBtn = $('refreshPreviewBtn');
const openTabBtn = $('openTabBtn');

const addProfileBtn = $('addProfileBtn');
const guideCollection = $('guideCollection');
const guideCount = $('guideCount');
const guideList = $('guideList');
const buildCombinedBtn = $('buildCombinedBtn');
const clearGuideBtn = $('clearGuideBtn');

let uploadedFile = null;
// Current editable project session (set after Preview / generation).
let projectId = null;
// Current editable combined guide id (set after Build Combined IG); mutually exclusive with projectId.
let combinedId = null;
let currentFiles = [];
let activeFile = null;
// Base URL of the site currently shown in the embedded preview (single or combined guide).
let previewBase = null;
// StructureDefinitions staged for a combined multi-profile guide: {name, xml}.
let guideXmls = [];

/** Files that can be edited in-place (all FSH source files in the project). */
function isEditable(path) {
    return path.toLowerCase().endsWith('.fsh');
}

/** True for the project's example FSH file (which can be regenerated from a JSON resource). */
function isExampleFile(path) {
    return isEditable(path) && path.includes('/examples/');
}

function setStatus(msg, kind = '') {
    statusEl.textContent = msg;
    statusEl.className = 'status' + (kind ? ' ' + kind : '');
}

/** Returns the XML to submit: pasted text wins, else the uploaded file contents. */
async function getXml() {
    const pasted = xmlInput.value.trim();
    if (pasted) return pasted;
    if (uploadedFile) return await uploadedFile.text();
    return '';
}

// ---- file selection ---------------------------------------------------------

function handleFile(file) {
    if (!file) return;
    uploadedFile = file;
    fileNameEl.textContent = file.name;
    xmlInput.value = '';
    resetProject();
    setStatus('Loaded ' + file.name + ' into the workspace.', 'ok');
    // Auto-generate and open the rendered IG site in a new tab.
    openSiteInNewTab();
}

/** Clears any active editable project session (called when the input XML changes). */
function resetProject() {
    projectId = null;
    combinedId = null;
    currentFiles = [];
    activeFile = null;
}

/**
 * Returns the id of an editable project session for the current input, creating one from the
 * current StructureDefinition XML if none exists yet. Edits are stored against this session so
 * they are reflected in the preview, the rendered site and the downloadable ZIP.
 */
async function ensureProject() {
    if (projectId) return projectId;
    const xml = await getXml();
    if (!xml) throw new Error('Provide a StructureDefinition first.');
    const res = await fetch('/api/project', {
        method: 'POST',
        headers: { 'Content-Type': 'application/xml' },
        body: xml
    });
    if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err.error || ('HTTP ' + res.status));
    }
    const data = await res.json();
    projectId = data.id;
    combinedId = null;
    currentFiles = data.files;
    return projectId;
}

/**
 * Opens the rendered HTML IG site for the current project session in a new browser tab. The tab
 * is opened synchronously (before the async call) so that browser popup blockers allow it. If a
 * session already exists, its (possibly edited) site is shown.
 */
async function openSiteInNewTab() {
    const xml = await getXml();
    if (!xml) {
        setStatus('Add a StructureDefinition XML file first.', 'err');
        return;
    }
    const tab = window.open('', '_blank');
    setStatus('Opening the CareForge IG experience...');
    try {
        const id = await ensureProject();
        const url = '/view/' + id + '/index.html';
        if (tab) {
            tab.location.href = url;
        } else {
            window.open(url, '_blank');
        }
        setStatus('Opened the IG experience in a new tab.', 'ok');
    } catch (e) {
        if (tab) tab.close();
        setStatus('Error: ' + e.message, 'err');
    }
}

/** Shows the embedded live preview and loads the current session's rendered site. */
function showSitePreview(base) {
    if (base) previewBase = base;
    if (!previewBase) return;
    previewSitePanel.hidden = false;
    refreshSitePreview();
}

/** Reloads the embedded preview iframe with a cache-busting timestamp. */
function refreshSitePreview() {
    if (!previewBase || previewSitePanel.hidden) return;
    sitePreview.src = previewBase + '/index.html?ts=' + Date.now();
}

// ---- combined multi-profile guide -------------------------------------------

/** Best-effort display name for a StructureDefinition XML (name, else id). */
function profileNameFromXml(xml) {
    const m = xml.match(/<name\s+value="([^"]+)"/i) || xml.match(/<id\s+value="([^"]+)"/i);
    return m ? m[1] : ('Profile ' + (guideXmls.length + 1));
}

/** Renders the staged-profiles collection panel. */
function renderGuideList() {
    guideCollection.hidden = guideXmls.length === 0;
    guideCount.textContent = guideXmls.length + (guideXmls.length === 1 ? ' profile' : ' profiles');
    guideList.innerHTML = '';
    guideXmls.forEach((p, i) => {
        const li = document.createElement('li');
        li.innerHTML = '<span class="guide-ic">🔥</span><span class="guide-name"></span>' +
            '<button class="btn btn-ghost btn-sm guide-remove" title="Remove">Remove</button>';
        li.querySelector('.guide-name').textContent = p.name;
        li.querySelector('.guide-remove').addEventListener('click', () => {
            guideXmls.splice(i, 1);
            renderGuideList();
        });
        guideList.appendChild(li);
    });
}

fileInput.addEventListener('change', (e) => handleFile(e.target.files[0]));

['dragenter', 'dragover'].forEach(evt =>
    dropzone.addEventListener(evt, (e) => {
        e.preventDefault();
        dropzone.classList.add('dragover');
    }));
['dragleave', 'drop'].forEach(evt =>
    dropzone.addEventListener(evt, (e) => {
        e.preventDefault();
        dropzone.classList.remove('dragover');
    }));
dropzone.addEventListener('drop', (e) => handleFile(e.dataTransfer.files[0]));

xmlInput.addEventListener('input', () => {
    if (xmlInput.value.trim()) {
        uploadedFile = null;
        fileNameEl.textContent = '';
        fileInput.value = '';
    }
    resetProject();
});

// ---- preview ----------------------------------------------------------------

$('viewSiteBtn').addEventListener('click', () => openSiteInNewTab());

$('previewBtn').addEventListener('click', async () => {
    const xml = await getXml();
    if (!xml) {
        setStatus('Add a StructureDefinition XML file first.', 'err');
        return;
    }
    setStatus('Building the CareForge workspace...');
    try {
        await ensureProject();
        renderFiles(currentFiles);
        showSitePreview('/view/' + projectId);
        setStatus('Workspace ready with ' + currentFiles.length + ' files. FSH sources are editable.', 'ok');
    } catch (e) {
        setStatus('Error: ' + e.message, 'err');
    }
});

refreshPreviewBtn.addEventListener('click', () => refreshSitePreview());
openTabBtn.addEventListener('click', () => {
    if (previewBase) {
        window.open(previewBase + '/index.html', '_blank');
    } else {
        openSiteInNewTab();
    }
});

// ---- multi-profile guide actions --------------------------------------------

addProfileBtn.addEventListener('click', async () => {
    const xml = await getXml();
    if (!xml) {
        setStatus('Upload or paste a StructureDefinition, then click Add to Guide.', 'err');
        return;
    }
    guideXmls.push({ name: profileNameFromXml(xml), xml });
    renderGuideList();
    // Clear the inputs so the next profile can be added.
    xmlInput.value = '';
    uploadedFile = null;
    fileNameEl.textContent = '';
    fileInput.value = '';
    resetProject();
    setStatus(guideXmls.length + ' profile(s) staged. Add more or click Build Combined IG.', 'ok');
});

clearGuideBtn.addEventListener('click', () => {
    guideXmls = [];
    renderGuideList();
    setStatus('Cleared staged profiles.', 'ok');
});

buildCombinedBtn.addEventListener('click', async () => {
    if (guideXmls.length === 0) {
        setStatus('Add at least one profile to the guide first.', 'err');
        return;
    }
    setStatus('Building the combined Implementation Guide...');
    try {
        const res = await fetch('/api/project/combined', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(guideXmls.map(p => p.xml))
        });
        if (!res.ok) {
            const err = await res.json().catch(() => ({}));
            throw new Error(err.error || ('HTTP ' + res.status));
        }
        const data = await res.json();
        // Combined guides are now editable: load their per-profile FSH files into the workspace.
        combinedId = data.id;
        projectId = null;
        currentFiles = data.files || [];
        renderFiles(currentFiles);
        showSitePreview('/view/' + data.id);
        previewSitePanel.scrollIntoView({ behavior: 'smooth', block: 'start' });
        setStatus('Combined IG built with ' + data.count + ' profile(s): '
            + (data.profiles || []).join(', ') + '. Edit any profile\u2019s FSH below and click Save.',
            'ok');
    } catch (e) {
        setStatus('Error: ' + e.message, 'err');
    }
});

const FILE_ICONS = {
    fsh: '🔥',
    yaml: '⚙', yml: '⚙', ini: '⚙',
    xml: '📄', md: '📘', txt: '📑',
    sh: '🖥', bat: '🖥'
};

function iconFor(path) {
    const ext = path.split('.').pop().toLowerCase();
    return FILE_ICONS[ext] || '📄';
}

/** Builds a nested {dirs, files} tree from flat file paths. */
function buildTree(files) {
    const root = { dirs: new Map(), files: [] };
    for (const f of files) {
        const parts = f.path.split('/');
        let node = root;
        for (let i = 0; i < parts.length - 1; i++) {
            const dir = parts[i];
            if (!node.dirs.has(dir)) {
                node.dirs.set(dir, { dirs: new Map(), files: [] });
            }
            node = node.dirs.get(dir);
        }
        node.files.push({ name: parts[parts.length - 1], file: f });
    }
    return root;
}

function renderFiles(files) {
    resultPanel.hidden = false;
    fileCount.textContent = files.length + ' files';
    fileList.innerHTML = '';

    const tree = buildTree(files);
    const liByPath = new Map();
    let firstFile = null;

    const renderNode = (node, depth) => {
        // directories first, alphabetically
        [...node.dirs.entries()].sort((a, b) => a[0].localeCompare(b[0]))
            .forEach(([name, child]) => {
                const li = document.createElement('li');
                li.className = 'tree-dir';
                li.style.paddingLeft = (10 + depth * 16) + 'px';
                li.innerHTML = '<span class="tw">▾</span><span class="folder">📁 ' + name + '</span>';
                fileList.appendChild(li);
                renderNode(child, depth + 1);
            });
        // then files
        node.files.sort((a, b) => a.name.localeCompare(b.name)).forEach(({ name, file }) => {
            const li = document.createElement('li');
            li.className = 'tree-file' + (isEditable(file.path) ? ' editable' : '');
            li.style.paddingLeft = (16 + depth * 16) + 'px';
            li.innerHTML = '<span class="ficon">' + iconFor(name) + '</span>' +
                '<span class="fname"></span>' +
                (isEditable(file.path) ? '<span class="edit-pencil" title="Editable">✏️</span>' : '');
            li.querySelector('.fname').textContent = name;
            li.addEventListener('click', () => selectFile(file));
            fileList.appendChild(li);
            liByPath.set(file.path, li);
            if (!firstFile) firstFile = file;
        });
    };

    renderNode(tree, 0);
    fileList._liByPath = liByPath;

    if (firstFile) selectFile(firstFile);
    resultPanel.scrollIntoView({ behavior: 'smooth', block: 'start' });
}

function selectFile(f) {
    activeFile = f;
    const liByPath = fileList._liByPath || new Map();
    liByPath.forEach(li => li.classList.remove('active'));
    const active = liByPath.get(f.path);
    if (active) active.classList.add('active');
    activeFilePath.textContent = f.path;

    const editable = isEditable(f.path);
    copyBtn.hidden = false;
    saveBtn.hidden = !editable;
    editBar.hidden = !editable;

    // The example FSH can also be (re)generated from a pasted FHIR JSON resource.
    // JSON import targets the single-profile session only; hide it for combined guides.
    const example = isExampleFile(f.path) && !combinedId;
    importJsonBtn.hidden = !example;
    if (!example) jsonImport.hidden = true;

    if (editable) {
        // Editable view: show the textarea, hide the highlighted preview.
        fileContentPre.hidden = true;
        fileEditor.hidden = false;
        fileEditor.value = f.content;
        saveBtn.disabled = true; // nothing changed yet
    } else {
        // Read-only view.
        fileEditor.hidden = true;
        fileContentPre.hidden = false;
        fileContent.textContent = f.content;
        fileContent.className = 'lang-' + f.path.split('.').pop().toLowerCase();
    }
}

// Enable Save only when the editor content differs from the saved file content.
fileEditor.addEventListener('input', () => {
    saveBtn.disabled = !activeFile || fileEditor.value === activeFile.content;
});

saveBtn.addEventListener('click', async () => {
    if (!activeFile) return;
    if (combinedId) {
        await saveCombinedFile();
        return;
    }
    if (!projectId) {
        setStatus('Build the workspace first to enable editing.', 'err');
        return;
    }
    const path = activeFile.path;
    const content = fileEditor.value;
    setStatus('Saving ' + path + ' to the workspace...');
    saveBtn.disabled = true;
    try {
        const res = await fetch('/api/project/' + projectId + '/file', {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ path, content })
        });
        if (!res.ok) {
            const err = await res.json().catch(() => ({}));
            throw new Error(err.error || ('HTTP ' + res.status));
        }
        const data = await res.json();
        // Refresh local state so the ZIP/site/preview all stay in sync.
        currentFiles = data.files;
        const updated = currentFiles.find(x => x.path === path) || { path, content };
        activeFile = updated;
        const li = (fileList._liByPath || new Map()).get(path);
        if (li) li.classList.add('edited');
        if (data.siteUpdated) refreshSitePreview();
        setStatus(data.siteUpdated
            ? 'Saved. The IG experience and export package were updated.'
            : 'Saved. The export package was updated.', 'ok');
    } catch (e) {
        setStatus('Error: ' + e.message, 'err');
        saveBtn.disabled = false;
    }
});

/** Saves an edit to one profile's FSH inside a combined guide, then refreshes the shared preview. */
async function saveCombinedFile() {
    const path = activeFile.path;
    const content = fileEditor.value;
    setStatus('Saving ' + path + ' to the combined guide...');
    saveBtn.disabled = true;
    try {
        const res = await fetch('/api/project/combined/' + combinedId + '/file', {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                profileIndex: activeFile.profileIndex,
                path: activeFile.realPath,
                content
            })
        });
        if (!res.ok) {
            const err = await res.json().catch(() => ({}));
            throw new Error(err.error || ('HTTP ' + res.status));
        }
        const data = await res.json();
        currentFiles = data.files || [];
        const updated = currentFiles.find(x => x.path === path) || activeFile;
        activeFile = updated;
        const li = (fileList._liByPath || new Map()).get(path);
        if (li) li.classList.add('edited');
        if (data.siteUpdated) refreshSitePreview();
        setStatus('Saved. The combined IG experience was updated.', 'ok');
    } catch (e) {
        setStatus('Error: ' + e.message, 'err');
        saveBtn.disabled = false;
    }
}

// ---- import example from JSON ----------------------------------------------

importJsonBtn.addEventListener('click', () => {
    jsonImport.hidden = !jsonImport.hidden;
    if (!jsonImport.hidden) jsonInput.focus();
});

cancelJsonBtn.addEventListener('click', () => {
    jsonImport.hidden = true;
});

convertJsonBtn.addEventListener('click', async () => {
    if (!projectId) {
        setStatus('Build the workspace first to enable editing.', 'err');
        return;
    }
    const json = jsonInput.value.trim();
    if (!json) {
        setStatus('Paste a FHIR example resource in JSON first.', 'err');
        return;
    }
    setStatus('Refreshing the example FSH from JSON...');
    convertJsonBtn.disabled = true;
    try {
        const res = await fetch('/api/project/' + projectId + '/example-json', {
            method: 'PUT',
            headers: { 'Content-Type': 'text/plain' },
            body: json
        });
        if (!res.ok) {
            const err = await res.json().catch(() => ({}));
            throw new Error(err.error || ('HTTP ' + res.status));
        }
        const data = await res.json();
        // Sync local state and show the regenerated example FSH in the editor.
        currentFiles = data.files;
        const updated = currentFiles.find(x => x.path === data.savedPath);
        if (updated) {
            selectFile(updated);
            const li = (fileList._liByPath || new Map()).get(data.savedPath);
            if (li) li.classList.add('edited');
        }
        jsonImport.hidden = true;
        refreshSitePreview();
        setStatus('Example FSH refreshed from JSON. The IG experience and export package were updated.', 'ok');
    } catch (e) {
        setStatus('Error: ' + e.message, 'err');
    } finally {
        convertJsonBtn.disabled = false;
    }
});

copyBtn.addEventListener('click', () => {
    const text = fileEditor.hidden ? fileContent.textContent : fileEditor.value;
    navigator.clipboard.writeText(text)
        .then(() => setStatus('Copied to clipboard.', 'ok'))
        .catch(() => setStatus('Copy failed.', 'err'));
});

// ---- download ---------------------------------------------------------------

$('downloadBtn').addEventListener('click', async () => {
    const xml = await getXml();
    if (!xml) {
        setStatus('Add a StructureDefinition XML file first.', 'err');
        return;
    }
    setStatus('Preparing the CareForge export package...');
    try {
        // Use the editable project session so any saved FSH edits are included in the ZIP.
        const id = await ensureProject();
        const res = await fetch('/api/project/' + id + '/download');
        if (!res.ok) {
            const err = await res.json().catch(() => ({}));
            throw new Error(err.error || ('HTTP ' + res.status));
        }
        const blob = await res.blob();
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = 'careforge-ig-workspace.zip';
        document.body.appendChild(a);
        a.click();
        a.remove();
        URL.revokeObjectURL(url);
        setStatus('Downloaded careforge-ig-workspace.zip', 'ok');
    } catch (e) {
        setStatus('Error: ' + e.message, 'err');
    }
});

// ---- sample -----------------------------------------------------------------

$('sampleBtn').addEventListener('click', async () => {
    setStatus('Loading the CareForge demo profile...');
    try {
        const res = await fetch('/api/convert/sample');
        if (!res.ok) throw new Error('HTTP ' + res.status);
        xmlInput.value = await res.text();
        uploadedFile = null;
        fileNameEl.textContent = '';
        fileInput.value = '';
        resetProject();
        setStatus('Demo profile loaded. Build the workspace or export the package when ready.', 'ok');
    } catch (e) {
        setStatus('Error: ' + e.message, 'err');
    }
});

// ---- open an existing project from the FSH List -----------------------------

/**
 * When the page is opened as index.html?project=<id> (from the FSH List "Edit FSH" button),
 * load that project's files straight into the Project Workspace so it can be edited in place.
 */
async function loadProjectFromQuery() {
    const id = new URLSearchParams(location.search).get('project');
    if (!id) return;
    setStatus('Loading project into the workspace\u2026');
    try {
        const res = await fetch('/api/project/' + encodeURIComponent(id));
        if (!res.ok) throw new Error('HTTP ' + res.status);
        const data = await res.json();
        projectId = id;
        combinedId = null;
        currentFiles = data.files || [];
        renderFiles(currentFiles);
        showSitePreview('/view/' + id);
        setStatus('Project loaded into the workspace. Edit any FSH file and click '
            + 'Save \u2014 the rendered view updates automatically.', 'ok');
    } catch (e) {
        setStatus('Could not load this project: ' + e.message
            + '. The session may have expired \u2014 rebuild it from its StructureDefinition.', 'err');
    }
}

loadProjectFromQuery();
