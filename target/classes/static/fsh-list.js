const $ = (id) => document.getElementById(id);

const fshListBody = $('fshListBody');
const fshListCount = $('fshListCount');
const fshListEmpty = $('fshListEmpty');
const refreshFshListBtn = $('refreshFshListBtn');

/** Fetches every profile definition built in this session and renders the table. */
async function loadFshList() {
    try {
        const res = await fetch('/api/project/list');
        if (!res.ok) throw new Error('HTTP ' + res.status);
        renderFshList(await res.json());
    } catch (e) {
        fshListBody.innerHTML = '';
        fshListEmpty.hidden = false;
        fshListEmpty.textContent = 'Could not load the profile list: ' + e.message;
    }
}

/** Renders one row per profile: Resource (link to details) + REST verb columns + actions. */
function renderFshList(rows) {
    fshListBody.innerHTML = '';
    fshListCount.textContent = rows.length + (rows.length === 1 ? ' profile' : ' profiles');
    fshListEmpty.hidden = rows.length > 0;
    fshListEmpty.textContent = 'No profile definitions yet. Build a profile from a '
        + 'StructureDefinition on the Workspace page to see it listed here.';
    rows.forEach(r => {
        const tr = document.createElement('tr');
        tr.innerHTML =
            '<td class="res"><a target="_blank"></a></td>' +
            '<td class="verb">R</td>' +
            '<td class="verb">TBD</td>' +
            '<td class="verb">TBD</td>' +
            '<td class="verb">None</td>' +
            '<td class="fsh-actions">' +
            '<button class="btn btn-primary btn-sm fsh-details">View details</button>' +
            '<button class="btn btn-ghost btn-sm fsh-edit">Edit FSH</button>' +
            '<button class="btn btn-ghost btn-sm fsh-download">Download ZIP</button>' +
            '<button class="btn btn-ghost btn-sm fsh-site">Open site</button></td>';
        const link = tr.querySelector('.res a');
        link.textContent = r.extension ? (r.name || r.id) : (r.type || r.name || r.id);
        link.href = r.detailUrl;
        tr.querySelector('.fsh-details').addEventListener('click',
            () => window.open(r.detailUrl, '_blank'));
        tr.querySelector('.fsh-edit').addEventListener('click',
            () => window.open('index.html?project=' + encodeURIComponent(r.id), '_blank'));
        tr.querySelector('.fsh-download').addEventListener('click',
            () => downloadZip(r.id));
        tr.querySelector('.fsh-site').addEventListener('click',
            () => window.open(r.siteUrl, '_blank'));
        fshListBody.appendChild(tr);
    });
}

/** Triggers a browser download of the project's FSH IG as a ZIP file. */
function downloadZip(id) {
    const a = document.createElement('a');
    a.href = '/api/project/' + encodeURIComponent(id) + '/download';
    a.download = 'careforge-ig-' + id + '.zip';
    document.body.appendChild(a);
    a.click();
    a.remove();
}

if (refreshFshListBtn) {
    refreshFshListBtn.addEventListener('click', () => loadFshList());
}
loadFshList();