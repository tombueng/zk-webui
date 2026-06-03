// zk-webui home page: an interactive, lazy-loading ZooKeeper tree.
// Expanding/selecting nodes loads data from the JSON REST API (/api/nodes) and updates the
// property pane in place — no full page reload. Mutations (create/update/delete/search) still use
// the server-rendered form post and reload, after which the tree restores the current selection.
(function () {
    'use strict';

    const root = document.querySelector('[data-current]');
    if (!root) return;
    const IS_ADMIN = root.getAttribute('data-admin') === 'true';
    const START_PATH = normalize(root.getAttribute('data-current') || '/');

    const treeEl = document.getElementById('zkTree');
    const leafBody = document.getElementById('leafBody');
    const breadcrumb = document.getElementById('breadcrumb');
    const currentPathInput = document.getElementById('currentPath');
    const displayPathInput = document.getElementById('displayPath');
    const currentPathLabel = document.getElementById('currentPathLabel');
    const exportBtn = document.getElementById('exportBtn');
    const exportPathLabel = document.getElementById('exportPathLabel');
    const leafCount = document.getElementById('leafCount');
    const addNodeParent = document.getElementById('addNodeParent');
    const spinner = document.getElementById('leafSpinner');
    const deletePropsBtn = document.getElementById('deletePropsBtn');
    const mainForm = document.getElementById('mainForm');

    let selectedPath = null;
    let selectionSeq = 0; // guards against overlapping selectNode() calls racing each other

    // ---- helpers ---------------------------------------------------------------------------

    function normalize(p) {
        if (!p) return '/';
        if (p[0] !== '/') p = '/' + p;
        if (p.length > 1 && p.endsWith('/')) p = p.slice(0, -1);
        return p;
    }

    function childPath(parent, name) {
        return parent === '/' ? '/' + name : parent + '/' + name;
    }

    function parentOf(p) {
        if (p === '/') return '/';
        const i = p.lastIndexOf('/');
        return i <= 0 ? '/' : p.slice(0, i);
    }

    async function fetchNode(path) {
        const r = await fetch('/api/nodes?path=' + encodeURIComponent(path), {
            headers: { 'Accept': 'application/json' }
        });
        if (!r.ok) throw new Error('HTTP ' + r.status);
        return r.json();
    }

    function el(tag, cls, text) {
        const e = document.createElement(tag);
        if (cls) e.className = cls;
        if (text != null) e.textContent = text;
        return e;
    }

    // ---- tree ------------------------------------------------------------------------------

    function makeNode(path, name, isRoot) {
        const node = el('div', 'tree-node');
        node.dataset.path = path;
        node.dataset.loaded = 'false';

        const row = el('div', 'tree-row');

        const caret = el('span', 'tree-caret');
        caret.appendChild(el('i', 'bi bi-chevron-right'));
        caret.addEventListener('click', function (e) { e.stopPropagation(); toggle(node); });

        const label = el('span', 'tree-label');
        label.appendChild(el('i', 'bi bi-folder-fill tree-folder-icon'));
        label.appendChild(el('span', 'tree-name', isRoot ? 'root' : name));
        label.addEventListener('click', function () { selectNode(path); });

        row.appendChild(caret);
        row.appendChild(label);

        if (IS_ADMIN && !isRoot) {
            const trash = el('span', 'tree-trash');
            trash.title = 'Delete node';
            trash.appendChild(el('i', 'bi bi-trash'));
            trash.addEventListener('click', function (e) { e.stopPropagation(); deleteNode(path); });
            row.appendChild(trash);
        }

        node.appendChild(row);
        node.appendChild(el('div', 'tree-children'));
        return node;
    }

    async function loadChildren(node) {
        if (node.dataset.loaded === 'true') return;
        const path = node.dataset.path;
        const children = node.querySelector('.tree-children');
        children.replaceChildren();
        let data;
        try {
            data = await fetchNode(path);
        } catch (e) {
            node.dataset.loaded = 'true';
            return;
        }
        (data.folders || []).forEach(function (name) {
            children.appendChild(makeNode(childPath(path, name), name, false));
        });
        node.dataset.loaded = 'true';
        node.classList.toggle('is-empty', (data.folders || []).length === 0);
    }

    async function toggle(node, forceOpen) {
        await loadChildren(node);
        const open = forceOpen != null ? forceOpen : !node.classList.contains('open');
        node.classList.toggle('open', open);
    }

    // Expand the tree down to `path`, returning the matching node element (or null).
    async function expandTo(path) {
        let node = treeEl.querySelector('.tree-node[data-path="/"]');
        if (path === '/') return node;
        const segments = path.split('/').filter(Boolean);
        let acc = '';
        for (const seg of segments) {
            acc = childPath(acc === '' ? '/' : acc, seg);
            await toggle(node, true);
            const next = node.querySelector(':scope > .tree-children > .tree-node[data-path="' + cssEscape(acc) + '"]');
            if (!next) return node; // path no longer exists
            node = next;
        }
        return node;
    }

    function cssEscape(s) {
        return (window.CSS && CSS.escape) ? CSS.escape(s) : s.replace(/["\\]/g, '\\$&');
    }

    function highlight(node) {
        treeEl.querySelectorAll('.tree-row.active').forEach(function (r) { r.classList.remove('active'); });
        if (node) {
            const row = node.querySelector(':scope > .tree-row');
            row.classList.add('active');
            row.scrollIntoView({ block: 'nearest' });
        }
    }

    // ---- selection / property pane ---------------------------------------------------------

    async function selectNode(path) {
        path = normalize(path);
        const token = ++selectionSeq;
        selectedPath = path;
        spinner.classList.remove('d-none');
        try {
            const node = await expandTo(path);
            if (token !== selectionSeq) return;   // a newer selection superseded us
            highlight(node);
            if (node) await toggle(node, true);   // clicking a node also expands it
            const data = await fetchNode(path);
            if (token !== selectionSeq) return;
            renderProperties(data);
            syncForm(path);
        } catch (e) {
            if (token === selectionSeq) leafBody.replaceChildren(emptyRow('Unable to load ' + path));
        } finally {
            if (token === selectionSeq) spinner.classList.add('d-none');
        }
    }

    function syncForm(path) {
        currentPathInput.value = path;
        displayPathInput.value = path;
        currentPathLabel.textContent = path;
        if (addNodeParent) addNodeParent.textContent = path;
        if (exportBtn) exportBtn.href = '/export?zkPath=' + encodeURIComponent(path);
        if (exportPathLabel) exportPathLabel.textContent = path;
        renderBreadcrumb(path);
        // keep the URL shareable without reloading
        history.replaceState(null, '', '/home?zkPath=' + encodeURIComponent(path));
    }

    function renderBreadcrumb(path) {
        breadcrumb.replaceChildren();
        const rootLi = el('li', 'breadcrumb-item');
        const rootA = el('a', null);
        rootA.href = '#';
        rootA.appendChild(el('i', 'bi bi-hdd-rack'));
        rootA.appendChild(document.createTextNode(' root'));
        rootA.addEventListener('click', function (e) { e.preventDefault(); selectNode('/'); });
        rootLi.appendChild(rootA);
        breadcrumb.appendChild(rootLi);

        let acc = '';
        path.split('/').filter(Boolean).forEach(function (seg) {
            acc = childPath(acc === '' ? '/' : acc, seg);
            const target = acc;
            const li = el('li', 'breadcrumb-item');
            const a = el('a', null, seg);
            a.href = '#';
            a.addEventListener('click', function (e) { e.preventDefault(); selectNode(target); });
            li.appendChild(a);
            breadcrumb.appendChild(li);
        });
    }

    function emptyRow(text) {
        const tr = el('tr');
        const td = el('td', 'text-muted small', text);
        td.colSpan = IS_ADMIN ? 3 : 2;
        tr.appendChild(td);
        return tr;
    }

    function renderProperties(data) {
        leafBody.replaceChildren();
        const leaves = data.leaves || [];
        if (leafCount) leafCount.textContent = leaves.length + (leaves.length === 1 ? ' property' : ' properties');
        if (leaves.length === 0) {
            leafBody.appendChild(emptyRow('No properties at this path'));
        } else {
            leaves.forEach(function (leaf) {
                const tr = el('tr');
                if (IS_ADMIN) {
                    const tdChk = el('td');
                    const chk = el('input', 'form-check-input');
                    chk.type = 'checkbox';
                    chk.name = 'propChkGroup';
                    chk.value = leaf.fullPath;
                    chk.addEventListener('change', updateDeleteState);
                    tdChk.appendChild(chk);
                    tr.appendChild(tdChk);
                }
                const tdName = el('td');
                if (IS_ADMIN) {
                    const a = el('a', 'text-decoration-none edit-prop', leaf.name);
                    a.href = '#';
                    a.dataset.name = leaf.name;
                    a.dataset.value = leaf.value;
                    a.addEventListener('click', function (e) { e.preventDefault(); openEdit(leaf.name, leaf.value); });
                    tdName.appendChild(a);
                } else {
                    tdName.textContent = leaf.name;
                }
                tr.appendChild(tdName);

                const tdVal = el('td');
                tdVal.appendChild(el('code', 'leaf-value', leaf.value));
                tr.appendChild(tdVal);

                leafBody.appendChild(tr);
            });
        }
        updateDeleteState();
    }

    function updateDeleteState() {
        if (!deletePropsBtn) return;
        const any = leafBody.querySelectorAll('input[name="propChkGroup"]:checked').length > 0;
        deletePropsBtn.disabled = !any;
    }

    // ---- node deletion (from the tree) -----------------------------------------------------

    function deleteNode(path) {
        if (!confirm('Delete node ' + path + ' and all its children?')) return;
        const holder = document.getElementById('nodeDeleteHolder');
        holder.replaceChildren();
        holder.appendChild(hidden('action', 'Delete'));
        holder.appendChild(hidden('nodeChkGroup', path));
        // after deletion, land on the parent
        displayPathInput.value = parentOf(path);
        mainForm.submit();
    }

    function hidden(name, value) {
        const i = document.createElement('input');
        i.type = 'hidden';
        i.name = name;
        i.value = value;
        return i;
    }

    // ---- property modal --------------------------------------------------------------------

    const modalEl = document.getElementById('propertyModal');
    const nameInput = document.getElementById('newProperty');
    const valueInput = document.getElementById('newValue');
    const modalTitle = document.getElementById('propertyModalTitle');
    const saveBtn = document.getElementById('savePropertyBtn');
    const updateBtn = document.getElementById('updatePropertyBtn');

    function setMode(update) {
        modalTitle.textContent = update ? 'Update Property' : 'Add Property';
        nameInput.readOnly = update;
        saveBtn.classList.toggle('d-none', update);
        updateBtn.classList.toggle('d-none', !update);
    }

    function openEdit(name, value) {
        nameInput.value = name;
        valueInput.value = value;
        setMode(true);
        bootstrap.Modal.getOrCreateInstance(modalEl).show();
    }

    const addBtn = document.getElementById('addPropertyBtn');
    if (addBtn) {
        addBtn.addEventListener('click', function () {
            nameInput.value = '';
            valueInput.value = '';
            setMode(false);
        });
    }
    if (modalEl) setMode(false);

    // ---- bootstrap -------------------------------------------------------------------------

    document.getElementById('treeRefresh').addEventListener('click', function () { buildTree(); });

    async function buildTree() {
        treeEl.replaceChildren();
        const rootNode = makeNode('/', 'root', true);
        treeEl.appendChild(rootNode);
        await toggle(rootNode, true);
        await selectNode(START_PATH);
    }

    buildTree();
})();
