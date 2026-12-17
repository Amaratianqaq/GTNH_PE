const appRoot = document.getElementById('app');
const modalRoot = document.getElementById('modal-root');
const toastEl = document.getElementById('toast');

const TABS = ['actions', 'crafting', 'workshop', 'quests', 'ages'];
const NAV_ITEMS = [
    { tab: 'actions', icon: '🪓', label: '采集行动', note: '手工获取原料' },
    { tab: 'crafting', icon: '🧰', label: '手工制作', note: '制作站与工具' },
    { tab: 'workshop', icon: '🏭', label: '工坊产线', note: '建造与配方' },
    { tab: 'quests', icon: '📜', label: '任务书', note: '下一步与奖励' },
    { tab: 'ages', icon: '🚩', label: '时代里程碑', note: '推进工业篇章' },
];
const REDUCED_MOTION = window.matchMedia('(prefers-reduced-motion: reduce)');

const app = {
    catalog: null,
    maps: null,
    recipesByBuilding: null,
    state: null,
    tab: 'actions',
    busy: false,
    modalKind: null,
    confirmCallback: null,
    lastFocus: null,
    seq: 0,
    appliedSeq: 0,
    receivedAt: 0,
    offlineShownKey: null,
    pollTimer: null,
    toastTimer: null,
    connected: true,
    sidebarKey: '',
};

const compactNumber = new Intl.NumberFormat('zh-CN', {
    notation: 'compact',
    maximumFractionDigits: 1,
});

const GEAR_SVG = `
<svg class="gear-svg" viewBox="0 0 64 64" aria-hidden="true">
  <g fill="none" stroke="currentColor" stroke-width="4.5" stroke-linecap="round">
    <path d="M32 9v9M32 46v9M9 32h9M46 32h9M15.7 15.7l6.4 6.4M41.9 41.9l6.4 6.4M48.3 15.7l-6.4 6.4M22.1 41.9l-6.4 6.4"/>
    <circle cx="32" cy="32" r="12"/>
    <circle cx="32" cy="32" r="3.2" fill="currentColor" stroke="none"/>
  </g>
</svg>`;

// ---------------------------------------------------------------------------
// 小工具：格式化与安全转义
// ---------------------------------------------------------------------------

function esc(value) {
    return String(value ?? '').replace(/[&<>"']/g, (character) => ({
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#39;',
    }[character]));
}

function fmt(value) {
    const number = Number(value) || 0;
    if (number >= 100000) {
        return compactNumber.format(number);
    }
    return Math.floor(number).toLocaleString('zh-CN');
}

function fmtExact(value) {
    return Math.floor(Number(value) || 0).toLocaleString('zh-CN');
}

function fmtDuration(millis) {
    if (millis > 0 && millis < 60_000 && millis % 1000 !== 0) {
        return `${Number((millis / 1000).toFixed(2))} 秒`;
    }
    const totalSeconds = Math.max(0, Math.ceil(millis / 1000));
    if (totalSeconds < 60) {
        return `${totalSeconds} 秒`;
    }
    const minutes = Math.floor(totalSeconds / 60);
    const seconds = totalSeconds % 60;
    if (minutes < 60) {
        return seconds ? `${minutes} 分 ${seconds} 秒` : `${minutes} 分钟`;
    }
    const hours = Math.floor(minutes / 60);
    const leftMinutes = minutes % 60;
    if (hours < 24) {
        return leftMinutes ? `${hours} 小时 ${leftMinutes} 分` : `${hours} 小时`;
    }
    const days = Math.floor(hours / 24);
    const leftHours = hours % 24;
    return leftHours ? `${days} 天 ${leftHours} 小时` : `${days} 天`;
}

function fmtClock(epochMillis) {
    return new Date(epochMillis).toLocaleTimeString('zh-CN', {
        hour12: false,
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit',
    });
}

function progressPct(duration, progress) {
    if (!duration) {
        return 0;
    }
    return Math.max(0, Math.min(100, (progress / duration) * 100));
}

function remainingText(duration, progress) {
    const left = duration - progress;
    if (left <= 0) {
        return '即将完成';
    }
    return `还剩 ${fmtDuration(left)}`;
}

function exactLocale(value) {
    return Math.floor(Number(value) || 0).toLocaleString('zh-CN');
}

function scrollBehavior() {
    return REDUCED_MOTION.matches ? 'auto' : 'smooth';
}

// ---------------------------------------------------------------------------
// 启动、请求与时钟
// ---------------------------------------------------------------------------

async function requestJson(url, options = {}) {
    let response;
    try {
        response = await fetch(url, { cache: 'no-store', ...options });
    } catch (networkError) {
        const error = new Error('无法连接本地服务，请确认游戏服务仍在运行');
        error.status = 0;
        throw error;
    }
    let payload = null;
    try {
        payload = await response.json();
    } catch (parseError) {
        // 非 JSON 的错误页同样按请求失败处理。
    }
    if (!response.ok) {
        const error = new Error(payload?.message || `请求失败（HTTP ${response.status}）`);
        error.status = response.status;
        error.code = payload?.code;
        throw error;
    }
    if (payload === null) {
        throw new Error('服务器返回了无法解析的数据');
    }
    return payload;
}

function makeMaps(catalog) {
    const byId = (items) => new Map((items ?? []).map((item) => [item.id, item]));
    const recipesByBuilding = new Map();
    for (const recipe of catalog.recipes ?? []) {
        if (!recipesByBuilding.has(recipe.buildingId)) {
            recipesByBuilding.set(recipe.buildingId, []);
        }
        recipesByBuilding.get(recipe.buildingId).push(recipe);
    }
    const craftingRecipesByStation = new Map();
    for (const recipe of catalog.craftingRecipes ?? []) {
        if (!craftingRecipesByStation.has(recipe.stationId)) {
            craftingRecipesByStation.set(recipe.stationId, []);
        }
        craftingRecipesByStation.get(recipe.stationId).push(recipe);
    }
    const toolsByFamily = new Map();
    for (const tool of catalog.tools ?? []) {
        if (!toolsByFamily.has(tool.family)) {
            toolsByFamily.set(tool.family, []);
        }
        toolsByFamily.get(tool.family).push(tool);
    }
    const craftingStationsByBuilding = new Map();
    for (const station of catalog.craftingStations ?? []) {
        if (!station.requiredBuildingId) {
            continue;
        }
        if (!craftingStationsByBuilding.has(station.requiredBuildingId)) {
            craftingStationsByBuilding.set(station.requiredBuildingId, []);
        }
        craftingStationsByBuilding.get(station.requiredBuildingId).push(station);
    }
    return {
        ages: byId(catalog.ages),
        resources: byId(catalog.resources),
        actions: byId(catalog.actions),
        buildings: byId(catalog.buildings),
        recipes: byId(catalog.recipes),
        milestones: byId(catalog.milestones),
        tools: byId(catalog.tools),
        craftingStations: byId(catalog.craftingStations),
        craftingRecipes: byId(catalog.craftingRecipes),
        recipesByBuilding,
        craftingRecipesByStation,
        toolsByFamily,
        craftingStationsByBuilding,
        structureBlueprints: byId(catalog.structureBlueprints),
        quests: byId(catalog.quests),
    };
}

function hasCraftingContent() {
    return (app.catalog?.craftingRecipes?.length ?? 0) > 0;
}

function tabIsAvailable(tab) {
    return TABS.includes(tab) && (tab !== 'crafting' || hasCraftingContent());
}

function visibleTabs() {
    return TABS.filter(tabIsAvailable);
}

function applyState(nextState) {
    app.state = nextState;
    app.receivedAt = performance.now();
}

function setConnection(connected, notify = false) {
    const changed = app.connected !== connected;
    app.connected = connected;
    const el = document.getElementById('connection-state');
    if (!el) {
        return;
    }
    el.classList.toggle('is-error', !connected);
    const label = document.getElementById('connection-text');
    if (label) {
        label.textContent = connected ? '世界运转中' : '连接中断，正在重试';
    }
    if (notify && changed && !connected) {
        showToast('与本地服务的连接中断，进度会在恢复后继续同步', 'error');
    }
}

async function boot() {
    try {
        const [catalog, state] = await Promise.all([
            requestJson('/api/catalog'),
            requestJson('/api/state'),
        ]);
        app.catalog = catalog;
        app.maps = makeMaps(catalog);
        applyState(state);
        const requestedTab = window.location.hash.replace(/^#/, '');
        app.tab = tabIsAvailable(requestedTab) ? requestedTab : 'actions';
        buildShell();
        setConnection(true);
        renderAll();
        window.setInterval(updateProgressBars, 100);
        schedulePoll();
    } catch (error) {
        renderBootError(error);
    }
}

function renderBootError(error) {
    appRoot.innerHTML = `
        <div class="boot-screen boot-error" role="alert">
            <div class="boot-mark is-error" aria-hidden="true">⚙</div>
            <p class="eyebrow">GEARBOUND IDLE</p>
            <h1 class="boot-title">炉火没能点着</h1>
            <p class="boot-copy">${esc(error.message || '无法读取游戏数据')}</p>
            <button class="btn btn-primary" type="button" data-action="retry-boot">重新加载</button>
        </div>`;
}

function schedulePoll() {
    window.clearTimeout(app.pollTimer);
    const delay = app.catalog?.tickMillis || 1000;
    app.pollTimer = window.setTimeout(async () => {
        if (document.visibilityState === 'visible') {
            await refreshState();
        }
        schedulePoll();
    }, delay);
}

async function refreshState() {
    if (app.busy || !app.catalog) {
        return;
    }
    const seq = ++app.seq;
    try {
        const nextState = await requestJson('/api/state');
        if (seq < app.appliedSeq) {
            return;
        }
        app.appliedSeq = seq;
        applyState(nextState);
        setConnection(true);
        renderPassive();
    } catch (error) {
        setConnection(false, true);
    }
}

async function sendCommand(path, body) {
    if (app.busy) {
        return null;
    }
    app.busy = true;
    const seq = ++app.seq;
    try {
        const nextState = await requestJson(path, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body ?? {}),
        });
        if (seq > app.appliedSeq) {
            app.appliedSeq = seq;
            applyState(nextState);
        }
        setConnection(true);
        app.busy = false;
        renderAll();
        return nextState;
    } catch (error) {
        app.busy = false;
        if (error.status === 0) {
            setConnection(false, true);
        }
        showToast(error.message || '操作失败，请稍后再试', 'error');
        renderAll();
        return null;
    }
}

function showToast(message, kind = 'info') {
    window.clearTimeout(app.toastTimer);
    toastEl.textContent = message;
    toastEl.className = `toast is-visible is-${kind}`;
    const icon = kind === 'error' ? '!' : '✓';
    toastEl.dataset.icon = icon;
    app.toastTimer = window.setTimeout(() => {
        toastEl.classList.remove('is-visible');
    }, 4200);
}

// ---------------------------------------------------------------------------
// 应用外壳
// ---------------------------------------------------------------------------

function buildShell() {
    const cap = fmtDuration(app.catalog.offlineCapSeconds * 1000);
    const navHtml = NAV_ITEMS.filter((item) => tabIsAvailable(item.tab)).map((item, index) => `
        <button type="button" class="nav-item" data-tab="${item.tab}" data-nav="${item.tab}">
            <span class="nav-icon" aria-hidden="true">${item.icon}</span>
            <span class="nav-copy"><span>${esc(item.label)}</span><small>${esc(item.note)}</small></span>
            <kbd>${index + 1}</kbd>
        </button>`).join('');
    appRoot.innerHTML = `
        <div class="app-shell">
            <aside class="sidebar" aria-label="游戏导航">
                <div class="brand">
                    <div class="brand-mark">${GEAR_SVG}</div>
                    <div class="brand-copy">
                        <span class="brand-kicker">GEARBOUND IDLE</span>
                        <h1>齿轮长阶</h1>
                    </div>
                </div>
                <button class="age-card" type="button" data-tab="ages" id="sidebar-age" aria-label="查看当前时代与下一个时代"></button>
                <nav class="main-nav" aria-label="主导航">
                    ${navHtml}
                </nav>
                <div class="sidebar-spacer"></div>
                <div class="idle-note">
                    <span class="idle-note-label">挂机规则</span>
                    <p>行动和设备会自动循环，不用逐次领取。离开后按最后一次同步起算，结算上限 ${esc(cap)}。</p>
                </div>
                <div class="sidebar-footer">
                    <span>v0.2.0 · 石器纵切</span>
                    <span>steam-age/1</span>
                </div>
            </aside>
            <header class="topbar" aria-label="运行状态">
                <div class="topbar-left">
                    <span class="status-pill" id="connection-state">
                        <span class="status-dot" aria-hidden="true"></span>
                        <span id="connection-text">世界运转中</span>
                    </span>
                    <span class="topbar-meta" id="topbar-meta"></span>
                </div>
                <div class="topbar-right">
                    <span class="sync-text" id="sync-time"></span>
                    <button class="help-button" type="button" data-action="show-help">玩法说明</button>
                </div>
            </header>
            <main id="main" class="main" tabindex="-1"></main>
            <aside id="right-rail" class="right-rail" aria-label="当前活动与材料库"></aside>
        </div>`;
}

// ---------------------------------------------------------------------------
// 通用读取
// ---------------------------------------------------------------------------

function ageOf(id) {
    return app.maps.ages.get(id);
}

function currentAge() {
    return ageOf(app.state.ageId);
}

function isUnlocked(requiredAge) {
    return ageOf(requiredAge).order <= currentAge().order;
}

function nextAge() {
    return app.catalog.ages.find((age) => age.order > currentAge().order) ?? null;
}

function stock(resourceId) {
    return Number(app.state.resources[resourceId] || 0);
}

function produced(resourceId) {
    return Number(app.state.lifetimeProduced[resourceId] || 0);
}

function machineById(machineId) {
    return app.state.machines.find((machine) => machine.id === machineId);
}

function countBuildings(buildingId) {
    return app.state.machines.filter((machine) => machine.buildingId === buildingId).length;
}

function canAfford(cost) {
    return Object.entries(cost).every(([id, need]) => stock(id) >= need);
}

function amountChips(amounts) {
    const entries = Object.entries(amounts || {});
    if (entries.length === 0) {
        return '<span class="io-chip io-none">无需原料</span>';
    }
    return entries.map(([id, amount]) => {
        const resource = app.maps.resources.get(id);
        return `<span class="io-chip" title="${esc(resource?.description || '')}">
            <span aria-hidden="true">${resource?.icon || '•'}</span>
            <span>${esc(resource?.name || id)}</span>
            <b>×${amount}</b>
        </span>`;
    }).join('');
}

function costChips(cost) {
    return Object.entries(cost).map(([id, need]) => {
        const resource = app.maps.resources.get(id);
        const have = stock(id);
        return `<span class="cost-chip ${have >= need ? '' : 'is-short'}" title="${esc(resource?.name || id)}：已有 ${exactLocale(have)}，需要 ${exactLocale(need)}">
            <span aria-hidden="true">${resource?.icon || '•'}</span>
            <span>${esc(resource?.name || id)}</span>
            <strong>${fmt(have)} / ${need}</strong>
        </span>`;
    }).join('');
}

function toolOutputChip(toolId) {
    const tool = app.maps.tools.get(toolId);
    return `<span class="io-chip tool-output-chip" title="${esc(tool?.description || '')}">
        <span aria-hidden="true">${tool?.icon || '🔧'}</span>
        <span>${esc(tool?.name || toolId)}</span>
        <b>×1</b>
    </span>`;
}

function recipeOutputChips(recipe) {
    const resourceOutputs = Object.keys(recipe.outputs || {}).length > 0
        ? amountChips(recipe.outputs)
        : '';
    const toolOutputs = (recipe.toolOutputs || []).map(toolOutputChip).join('');
    return resourceOutputs + toolOutputs || '<span class="io-chip io-none">无产出</span>';
}

function reusableInputChips(amounts) {
    return Object.entries(amounts || {}).map(([id, amount]) => {
        const resource = app.maps.resources.get(id);
        return `<span class="io-chip is-catalyst" title="需要持有 ${esc(resource?.name || id)} ${amount}，但不会被消耗">
            <span aria-hidden="true">${resource?.icon || '•'}</span>
            <span>${esc(resource?.name || id)}</span>
            <b>×${amount}</b>
            <small>不消耗</small>
        </span>`;
    }).join('');
}

function recipeFlow(recipe) {
    return `<div class="recipe-flow">
        <div class="io-group">${amountChips(recipe.inputs)}${reusableInputChips(recipe.reusableInputs)}</div>
        <span class="flow-arrow" aria-hidden="true">→</span>
        <div class="io-group">${recipeOutputChips(recipe)}</div>
        <span class="cycle-time">${esc(fmtDuration(recipe.durationMillis))}</span>
    </div>`;
}

function requirementDetails(requirement) {
    let label;
    let icon;
    let name;
    let current;
    if (requirement.type === 'haveResource') {
        const resource = app.maps.resources.get(requirement.resourceId);
        label = '持有';
        icon = resource?.icon || '•';
        name = resource?.name || requirement.resourceId;
        current = stock(requirement.resourceId);
    } else if (requirement.type === 'lifetimeProduced') {
        const resource = app.maps.resources.get(requirement.resourceId);
        label = '累计产出';
        icon = resource?.icon || '•';
        name = resource?.name || requirement.resourceId;
        current = produced(requirement.resourceId);
    } else {
        const building = app.maps.buildings.get(requirement.buildingId);
        label = '建成';
        icon = building?.icon || '•';
        name = building?.name || requirement.buildingId;
        current = countBuildings(requirement.buildingId);
    }
    return {
        label,
        icon,
        name,
        current,
        target: requirement.amount,
        ok: current >= requirement.amount,
        pct: Math.min(100, (current / requirement.amount) * 100),
    };
}

function requirementRowHtml(requirement, compact = false) {
    const data = requirementDetails(requirement);
    return `<div class="req-row ${data.ok ? 'is-done' : ''} ${compact ? 'is-compact' : ''}">
        <div class="req-top">
            <span class="req-label"><i class="req-mark" aria-hidden="true">${data.ok ? '✓' : '○'}</i>${data.label}
                <span class="req-entity"><span aria-hidden="true">${data.icon}</span>${esc(data.name)}</span>
                <b>${fmt(data.current)} / ${data.target}</b></span>
            <span class="req-percent">${Math.round(data.pct)}%</span>
        </div>
        <div class="mini-meter" aria-hidden="true"><span style="width:${data.pct.toFixed(1)}%"></span></div>
    </div>`;
}

function questClaimed(quest) {
    return (app.state.claimedQuests || []).includes(quest.id);
}

function questComplete(quest) {
    return (quest.requirements || []).every((requirement) => requirementDetails(requirement).ok);
}

function visibleQuests() {
    return (app.catalog.quests || []).filter((quest) => isUnlocked(quest.requiredAge));
}

function sortedQuests(quests) {
    return [...quests].sort((left, right) => left.order - right.order || left.id.localeCompare(right.id));
}

function nextMainQuest() {
    return sortedQuests(visibleQuests().filter((quest) => quest.main && !questClaimed(quest)))[0] ?? null;
}

function rewardText(rewards) {
    return Object.entries(rewards || {}).map(([resourceId, amount]) => {
        const resource = app.maps.resources.get(resourceId);
        return `${resource?.name || resourceId} ×${amount}`;
    }).join('、');
}

// ---------------------------------------------------------------------------
// 主视图：采集、工坊、时代
// ---------------------------------------------------------------------------

function viewHead(eyebrow, title, lede, summaryLabel, summaryValue, summarySuffix) {
    return `<section class="view-head">
        <div class="view-heading">
            <p class="eyebrow">${esc(eyebrow)}</p>
            <h2>${esc(title)}</h2>
            <p class="lede">${esc(lede)}</p>
        </div>
        <div class="view-summary" aria-label="${esc(summaryLabel)}">
            <span class="summary-label">${esc(summaryLabel)}</span>
            <strong>${esc(summaryValue)}<small>${esc(summarySuffix || '')}</small></strong>
        </div>
    </section>`;
}

function actionsView() {
    const actions = app.catalog.actions;
    const unlockedCount = actions.filter((action) => isUnlocked(action.requiredAge)).length;
    const hasAnyProgress = Boolean(
        app.state.activeActionId
        || app.state.machines.length
        || Object.keys(app.state.resources).length
        || app.state.claimedMilestones.length
    );
    let html = viewHead('手工阶段', '采集行动',
        '选一项行动持续采集。手工一次只做一件事，机器建好后会自动加工。',
        '已解锁行动', String(unlockedCount), ` / ${actions.length}`);
    if (!hasAnyProgress) {
        html += onboardingHtml();
    }
    html += `<div class="section-bar">
        <h3>可执行行动</h3>
        <span>同一时间只进行一项 · 切换会清空当前进度</span>
    </div>
    <div class="action-grid">${actions.map(actionCardHtml).join('')}</div>
    ${oreSitesHtml()}
    <div class="tip-strip">
        <span class="tip-mark">提示</span>
        <p>先选「伐木」「挖取沙砾」，到<button class="inline-link" type="button" data-tab="crafting">手工制作</button>劈木板、削木棍、打制燧石；再到<button class="inline-link" type="button" data-tab="workshop">工坊产线</button>建工作台，做第一把斧或镐。工具会解锁更快的手工行动；再用熔炉、研钵、焦炉、勘探与铁工具备齐材料，在冶炼炉中铸出 4 块青铜锭，领取里程碑进入青铜时代。</p>
    </div>`;
    return html;
}

function oreSitesHtml() {
    const sites = app.catalog.oreSites ?? [];
    if (sites.length === 0) {
        return '';
    }
    const typeNames = { outcrop: '保底露头', small_ore: '小矿', vein: '矿脉点' };
    const cards = sites.map((site) => {
        const resource = app.maps.resources.get(site.resourceId);
        const kind = typeNames[site.siteType] || site.siteType;
        return `<article class="ore-site-card ${site.guaranteedInStartingArea ? 'is-guaranteed' : ''}">
            <div class="ore-site-head">
                <div class="emoji-tile" aria-hidden="true">${site.icon}</div>
                <div class="ore-site-copy">
                    <div class="title-line">
                        <h3>${esc(site.name)}</h3>
                        <span class="tag">${esc(kind)}</span>
                        ${site.guaranteedInStartingArea ? '<span class="tag tag-claimed">出生区保底</span>' : ''}
                    </div>
                    <p>${esc(site.description)}</p>
                </div>
            </div>
            <div class="ore-site-meta">每次 ${resource?.icon || '•'} ${esc(resource?.name || site.resourceId)} ×${site.yieldPerHarvest} · ${esc(fmtDuration(site.harvestDurationMillis))}</div>
            <div class="craft-tools-row"><span>工具要求</span>${toolRequirementChips(site)}</div>
        </article>`;
    }).join('');
    return `<section class="ore-sites-section">
        <div class="section-bar">
            <h3>勘探情报</h3>
            <span>${sites.length} 处已知矿点 · 当前行动与未来地图共用同一份定义</span>
        </div>
        <div class="ore-sites-grid">${cards}</div>
    </section>`;
}

function onboardingHtml() {
    return `<section class="onboarding" aria-label="起步指引">
        <div class="onboarding-lead">
            <p class="eyebrow">起步指引</p>
            <h3>先让双手动起来</h3>
            <p>无需反复点击。选好行动，它就会一直采集到你把双手交给机器。</p>
        </div>
        <ol class="onboarding-steps">
            <li><span class="step-number">01</span><div><strong>选择采集行动</strong><span>先采原木与沙砾：原木劈成木板，沙砾凑三份打制燧石。</span></div></li>
            <li><span class="step-number">02</span><div><strong>搭起工作台与第一把工具</strong><span>在「手工制作」备好木板、木棍与燧石，到「工坊产线」建工作台，再制作木斧或燧石斧。</span></div></li>
            <li><span class="step-number">03</span><div><strong>走向青铜收束</strong><span>用工具提速采集，砌熔炉与研钵，烧砖搭焦炉并干馏木炭/杂酚油；备好熔岩、铜锡矿石与铁工具，在冶炼炉里合金出 4 份熔融青铜并浇铸成 4 块青铜锭，即可领取「铸出第一炉青铜」进入青铜时代。</span></div></li>
        </ol>
    </section>`;
}

function actionCardHtml(action) {
    const unlocked = isUnlocked(action.requiredAge);
    const active = app.state.activeActionId === action.id;
    const requiredAge = ageOf(action.requiredAge);
    const toolRequirements = action.toolRequirements || [];
    const waitingForTool = active && app.state.actionProgressMillis === 0
        && missingToolRequirements(action).length > 0;
    const pct = active && !waitingForTool
        ? progressPct(action.durationMillis, app.state.actionProgressMillis) : 0;
    let footer;
    if (active && waitingForTool) {
        footer = `<div class="meter" aria-label="当前行动进度">
                <span class="meter-fill" data-progress-kind="action" style="width:0%"></span>
            </div>
            <div class="meter-caption">
                <span>等待可用工具</span>
                <span data-remaining-kind="action">等待工具</span>
            </div>`;
    } else if (active) {
        footer = `<div class="meter" aria-label="当前行动进度">
                <span class="meter-fill" data-progress-kind="action" style="width:${pct.toFixed(2)}%"></span>
            </div>
            <div class="meter-caption">
                <span>正在采集 · 自动循环</span>
                <span data-remaining-kind="action">${esc(remainingText(action.durationMillis, app.state.actionProgressMillis))}</span>
            </div>`;
    } else if (unlocked && missingToolRequirements(action).length === 0) {
        footer = `<button class="btn btn-primary btn-block" type="button" data-action="select-action" data-id="${esc(action.id)}">开始${esc(action.name)}</button>`;
    } else if (unlocked) {
        footer = '<div class="locked-note"><span>工具未备</span>先在「手工制作」制作或修理可用工具</div>';
    } else {
        footer = `<div class="locked-note"><span>未解锁</span>进入「${esc(requiredAge.name)}」后开放</div>`;
    }
    return `<article class="action-card age-${esc(action.requiredAge)} ${active ? 'is-active' : ''} ${unlocked ? '' : 'is-locked'}">
        <div class="card-top">
            <div class="emoji-tile ${active ? 'is-glowing' : ''}" aria-hidden="true">${action.icon}</div>
            <div class="card-title">
                <div class="title-line">
                    <h3>${esc(action.name)}</h3>
                    ${active ? (waitingForTool
                        ? '<span class="tag tag-waiting">等待工具</span>'
                        : '<span class="tag tag-live"><i></i>进行中</span>') : ''}
                    ${!unlocked ? '<span class="tag">未解锁</span>' : ''}
                </div>
                <p class="card-desc">${esc(action.description)}</p>
            </div>
        </div>
        <div class="yield-row">
            <span class="yield-label">每次收获</span>
            <div class="io-group">${amountChips(action.outputs)}</div>
            <span class="cycle-time">${esc(fmtDuration(action.durationMillis))}</span>
        </div>
        ${toolRequirements.length > 0
            ? `<div class="craft-tools-row action-tool-row"><span>工具要求</span>${toolRequirementChips(action)}</div>`
            : ''}
        <div class="card-footer">${footer}</div>
    </article>`;
}

function workshopView() {
    const buildings = app.catalog.buildings;
    const unlockedBuildings = buildings.filter((building) => isUnlocked(building.requiredAge));
    const lockedBuildings = buildings.filter((building) => !isUnlocked(building.requiredAge));
    const futureAges = [...new Set(lockedBuildings.map((building) => ageOf(building.requiredAge).name))].join('、');
    const futureBlock = lockedBuildings.length
        ? `<details class="future-buildings">
                <summary>
                    <span class="future-fold-mark">后续时代</span>
                    <span class="future-fold-copy">还有 ${lockedBuildings.length} 台设备<small>${esc(futureAges)}解锁 · 点击展开</small></span>
                    <span class="future-fold-chevron" aria-hidden="true">⌄</span>
                </summary>
                <div class="future-building-list">${lockedBuildings.map(buildingCardHtml).join('')}</div>
            </details>`
        : '';
    const legacyBuildings = buildings.filter((building) => building.legacy);
    const legacyNote = legacyBuildings.length
        ? `<div class="hint-strip legacy-note">
            <span class="hint-mark">旧线</span>
            <p>标着「旧线」的${legacyBuildings.map((building) => `「${esc(building.name)}」`).join('')}是为旧存档保留的简化产线，不再计入青铜收束；新主线请走熔炉、焦炉、勘探、铁制工具与冶炼炉。</p>
        </div>`
        : '';
    return viewHead('机器接替双手', '工坊产线',
        '建好的设备按已选配方自动循环。原料不足时它只会待机，不会消耗不存在的材料。',
        '已解锁设备', String(unlockedBuildings.length), ` / ${buildings.length}`)
        + legacyNote
        + `<div class="section-bar">
            <h3>生产设备</h3>
            <span>${app.state.machines.length} 台已建成 · 最多可建 ${buildings.reduce((sum, building) => sum + building.maxCount, 0)} 台</span>
        </div>
        <div class="hint-strip">
            <span class="hint-mark">规则</span>
            <p>所有设备共享材料库。多台设备争用同一种原料时，按建造顺序分配；切换配方或暂停后继续，都不会退回已投入的原料。</p>
        </div>
        <div class="building-list">${unlockedBuildings.map(buildingCardHtml).join('')}</div>
        ${futureBlock}`;
}

function buildingCardHtml(building) {
    const unlocked = isUnlocked(building.requiredAge);
    const requiredAge = ageOf(building.requiredAge);
    const instances = app.state.machines.filter((machine) => machine.buildingId === building.id);
    const count = instances.length;
    const maxed = count >= building.maxCount;
    const affordable = canAfford(building.cost);
    const recipeDefs = app.maps.recipesByBuilding.get(building.id) || [];
    const hasRecipes = recipeDefs.length > 0;
    const craftingStations = app.maps.craftingStationsByBuilding.get(building.id) || [];
    const isCraftingStationBuilding = craftingStations.length > 0;
    const blueprint = building.blueprintId ? app.maps.structureBlueprints.get(building.blueprintId) : null;

    let buttonLabel;
    if (!unlocked) {
        buttonLabel = `进入「${requiredAge.name}」后解锁`;
    } else if (maxed) {
        buttonLabel = '已达上限';
    } else if (!affordable) {
        buttonLabel = '材料不足';
    } else {
        buttonLabel = count > 0 ? `再建一台 · ${count + 1}/${building.maxCount}` : '建造';
    }
    const disabled = !unlocked || maxed || !affordable;
    const instancesHtml = instances.length
        ? instances.map((machine, index) => machineRowHtml(machine, index + 1, building)).join('')
        : `<p class="empty-instances">尚未建造。${hasRecipes
            ? '建好后会按所选配方自动循环。'
            : isCraftingStationBuilding
                ? `建好后会解锁${craftingStations.map((station) => `「${station.name}」`).join('、')}的手工配方。`
                : '它是当前版本的时代建筑。'}</p>`;

    return `<article class="building-card age-${esc(building.requiredAge)} ${unlocked ? '' : 'is-locked'}">
        <div class="building-head">
            <div class="emoji-tile emoji-tile-large" aria-hidden="true">${building.icon}</div>
            <div class="building-copy">
                <div class="title-line">
                    <h3>${esc(building.name)}</h3>
                    <span class="count-badge">${count} / ${building.maxCount}</span>
                    ${!hasRecipes && !isCraftingStationBuilding ? '<span class="tag tag-milestone">时代建筑</span>' : ''}
                    ${isCraftingStationBuilding ? '<span class="tag">制作站</span>' : ''}
                    ${blueprint ? `<span class="tag" title="${esc(blueprint.description)}">蓝图 ${blueprint.width}×${blueprint.height}</span>` : ''}
                    ${building.legacy ? '<span class="tag tag-legacy">旧线</span>' : ''}
                    ${!unlocked ? '<span class="tag">未解锁</span>' : ''}
                </div>
                <p class="building-desc">${esc(building.description)}</p>
            </div>
        </div>
        <div class="build-strip">
            <div class="costs">
                <span class="costs-label">建造材料</span>
                <div class="cost-list">${costChips(building.cost)}</div>
            </div>
            <button class="btn ${disabled ? '' : 'btn-primary'} btn-build" type="button"
                    data-action="build" data-id="${esc(building.id)}" ${disabled ? 'disabled' : ''}>
                ${esc(buttonLabel)}
            </button>
        </div>
        <div class="instances">${instancesHtml}</div>
    </article>`;
}

function machineRowHtml(machine, index, building) {
    const recipeDefs = app.maps.recipesByBuilding.get(building.id) || [];
    const recipe = machine.recipeId ? app.maps.recipes.get(machine.recipeId) : null;
    if (recipeDefs.length === 0) {
        const craftingStations = app.maps.craftingStationsByBuilding.get(building.id) || [];
        if (craftingStations.length > 0) {
            return `<div class="machine-row milestone-machine">
                <div class="machine-head">
                    <span class="instance-name"><span class="instance-index">#${index}</span>${esc(building.name)}</span>
                    <span class="status-tag is-sealed"><i></i>已建成</span>
                </div>
                <p class="milestone-machine-copy">制作站已建成。前往「手工制作」使用${craftingStations.map((station) => `「${esc(station.name)}」`).join('、')}的手工配方。</p>
            </div>`;
        }
        return `<div class="machine-row milestone-machine">
            <div class="machine-head">
                <span class="instance-name"><span class="instance-index">#${index}</span>${esc(building.name)}</span>
                <span class="status-tag is-sealed"><i></i>已落成</span>
            </div>
            <p class="milestone-machine-copy">时代建筑已落成。前往「时代里程碑」翻开新篇章。</p>
        </div>`;
    }

    const available = recipeDefs.filter((item) => isUnlocked(item.requiredAge));
    let statusClass = 'is-waiting';
    let statusLabel = '待机';
    if (!machine.enabled) {
        statusClass = 'is-paused';
        statusLabel = '已暂停';
    } else if (machine.active) {
        statusClass = 'is-running';
        statusLabel = '运转中';
    } else if (!recipe) {
        statusLabel = '未选配方';
    }

    let recipeControl;
    if (available.length > 1) {
        recipeControl = `<select class="recipe-select" data-machine-recipe="${esc(machine.id)}" aria-label="${esc(building.name)} #${index} 的配方">
            ${available.map((item) => `<option value="${esc(item.id)}" ${item.id === machine.recipeId ? 'selected' : ''}>${esc(item.name)}</option>`).join('')}
        </select>`;
    } else if (recipe) {
        recipeControl = `<span class="recipe-fixed">${esc(recipe.name)}</span>`;
    } else {
        recipeControl = '<span class="recipe-fixed is-warning">当前时代尚无可用配方</span>';
    }

    const pct = recipe && machine.active ? progressPct(recipe.durationMillis, machine.progressMillis) : 0;
    const meter = recipe && machine.active
        ? `<div class="meter meter-machine ${machine.enabled ? '' : 'is-paused'}" aria-label="设备周期进度">
                <span class="meter-fill" data-progress-kind="machine" data-machine-id="${esc(machine.id)}" style="width:${pct.toFixed(2)}%"></span>
            </div>
            <div class="meter-caption">
                <span>${machine.enabled ? '本轮进行中' : '本轮已暂停'}</span>
                <span data-remaining-kind="machine" data-machine-id="${esc(machine.id)}">${esc(remainingText(recipe.durationMillis, machine.progressMillis))}</span>
            </div>`
        : '';

    return `<div class="machine-row ${statusClass}">
        <div class="machine-head">
            <span class="instance-name"><span class="instance-index">#${index}</span>${esc(building.name)} <small>${esc(machine.id)}</small></span>
            <div class="machine-actions">
                <span class="status-tag ${statusClass}"><i></i>${statusLabel}</span>
                <button class="btn btn-small btn-quiet" type="button" data-action="toggle-machine" data-id="${esc(machine.id)}">
                    ${machine.enabled ? '暂停' : '继续'}
                </button>
            </div>
        </div>
        <div class="machine-recipe-line">
            ${recipeControl}
            ${recipe ? recipeFlow(recipe) : ''}
        </div>
        ${meter}
    </div>`;
}

// ---------------------------------------------------------------------------
// 手工制作（仅在内容包提供制作配方时显示）
// ---------------------------------------------------------------------------

function craftingStationAvailable(station) {
    if (!station || !isUnlocked(station.requiredAge)) {
        return false;
    }
    return !station.requiredBuildingId || countBuildings(station.requiredBuildingId) > 0;
}

function craftingStationUnavailableReason(station) {
    if (!station) {
        return '制作站不存在';
    }
    if (!isUnlocked(station.requiredAge)) {
        return `进入「${ageOf(station.requiredAge).name}」后解锁`;
    }
    if (station.requiredBuildingId && countBuildings(station.requiredBuildingId) === 0) {
        const building = app.maps.buildings.get(station.requiredBuildingId);
        return `需先建成「${building?.name || station.requiredBuildingId}」`;
    }
    return '';
}

function craftingRecipeAvailable(recipe) {
    return isUnlocked(recipe.requiredAge)
        && craftingStationAvailable(app.maps.craftingStations.get(recipe.stationId));
}

function toolRequirementChips(recipe) {
    const requirements = recipe.toolRequirements || [];
    if (requirements.length === 0) {
        return '<span class="tool-chip tool-none">无需工具</span>';
    }
    return requirements.map((requirement) => {
        const candidates = (app.maps.toolsByFamily.get(requirement.family) || [])
            .filter((tool) => tool.tier >= requirement.minTier)
            .sort((left, right) => left.tier - right.tier || left.id.localeCompare(right.id));
        const example = candidates[0];
        const higherTierAvailable = example && candidates.some((tool) => tool.tier > example.tier);
        const owned = candidates.some((tool) => Number(app.state.toolDurability?.[tool.id] || 0) > 0);
        const label = example
            ? `${example.name}${higherTierAvailable ? ' 或更高' : ''}`
            : `${requirement.family} ≥ ${requirement.minTier} 级`;
        return `<span class="tool-chip ${owned ? 'is-have' : 'is-missing'}" title="需要 ${esc(requirement.family)} 等级 ${requirement.minTier} 或更高${owned ? '；已有可用工具' : '；缺少可用工具'}">
            <span aria-hidden="true">${example?.icon || '🔧'}</span>${esc(label)}
        </span>`;
    }).join('');
}

function missingToolRequirements(item) {
    return (item?.toolRequirements || []).filter((requirement) =>
        !(app.maps.toolsByFamily.get(requirement.family) || []).some((tool) =>
            tool.tier >= requirement.minTier
            && Number(app.state.toolDurability?.[tool.id] || 0) > 0));
}

function craftingView() {
    const recipes = app.catalog.craftingRecipes ?? [];
    const stations = app.catalog.craftingStations ?? [];
    const unlockedCount = recipes.filter((recipe) =>
        craftingRecipeAvailable(recipe) && missingToolRequirements(recipe).length === 0).length;
    const active = app.state.activeCraftingId ? app.maps.craftingRecipes.get(app.state.activeCraftingId) : null;
    const activeStation = active ? app.maps.craftingStations.get(active.stationId) : null;
    const groups = stations
        .map((station) => ({ station, recipes: app.maps.craftingRecipesByStation.get(station.id) || [] }))
        .filter((group) => group.recipes.length > 0);
    const jobHtml = active
        ? craftingJobHtml(active, activeStation)
        : `<div class="hint-strip">
            <span class="hint-mark">制作</span>
            <p>选择一个配方后会持续循环。原料与工具耐久在周期开始时扣除；工具不会被配方消耗，损坏的工具不能参与制作。</p>
        </div>`;
    return viewHead('制作站与工具', '手工制作',
        '手工制作与采集、设备产线并行推进。同一时间只进行一个制作任务，切换配方会清零当前周期。',
        '可执行配方', String(unlockedCount), ` / ${recipes.length}`)
        + jobHtml
        + toolBeltHtml()
        + groups.map((group) => craftingStationHtml(group.station, group.recipes)).join('')
        + `<div class="tip-strip">
            <span class="tip-mark">提示</span>
            <p>制作任务优先于自动设备消耗共享原料；缺原料或缺可用工具时只会待机，不会扣除任何东西。工具损坏后在「随身工具」中修理即可恢复。</p>
        </div>`;
}

function craftingJobHtml(recipe, station) {
    const progress = Number(app.state.craftingProgressMillis || 0);
    const started = progress > 0;
    const pct = progressPct(recipe.durationMillis, progress);
    const outputIcon = app.maps.resources.get(Object.keys(recipe.outputs || {})[0])?.icon
        || app.maps.tools.get((recipe.toolOutputs || [])[0])?.icon || '🧰';
    return `<section class="craft-active-card">
        <div class="rail-head">
            <span class="eyebrow">当前制作</span>
            <span class="live-chip"><i></i>自动循环</span>
        </div>
        <div class="craft-active-main">
            <div class="emoji-tile" aria-hidden="true">${outputIcon}</div>
            <div class="craft-active-copy">
                <h3>${esc(recipe.name)}</h3>
                <p>${esc(station?.name || recipe.stationId)} · ${esc(fmtDuration(recipe.durationMillis))} / 次</p>
            </div>
            <button class="btn btn-small btn-quiet" type="button" data-action="stop-crafting">停止制作</button>
        </div>
        <div class="meter" aria-label="制作周期进度">
            <span class="meter-fill" data-progress-kind="craft" style="width:${pct.toFixed(2)}%"></span>
        </div>
        <div class="meter-caption">
            <span>${started ? '正在制作' : '等待原料与工具'}</span>
            <span data-remaining-kind="craft">${started ? esc(remainingText(recipe.durationMillis, progress)) : '待启动'}</span>
        </div>
        <div class="craft-tools-row"><span>工具要求</span>${toolRequirementChips(recipe)}</div>
    </section>`;
}

function toolBeltHtml() {
    const entries = Object.entries(app.state.toolDurability || {})
        .filter(([toolId]) => app.maps.tools.has(toolId))
        .map(([toolId, durability]) => ({
            tool: app.maps.tools.get(toolId),
            durability: Number(durability) || 0,
        }));
    if (entries.length === 0) {
        return '';
    }
    const broken = entries.filter((entry) => entry.durability <= 0).length;
    const cards = entries.map(({ tool, durability }) => {
        const full = durability >= tool.maxDurability;
        const pct = progressPct(tool.maxDurability, durability);
        const repairCost = Object.entries(tool.repairCost || {});
        const canRepair = repairCost.every(([resourceId, need]) => stock(resourceId) >= need);
        const costHtml = repairCost.length === 0
            ? '<span class="tool-cost">无需材料</span>'
            : repairCost.map(([resourceId, need]) => {
                const resource = app.maps.resources.get(resourceId);
                return `<span class="tool-cost ${stock(resourceId) >= need ? '' : 'is-short'}"><span aria-hidden="true">${resource?.icon || '•'}</span>${esc(resource?.name || resourceId)} ×${need}</span>`;
            }).join('');
        const actionHtml = full
            ? '<span class="tag tag-claimed">满耐久</span>'
            : `<button class="btn btn-small ${canRepair ? 'btn-primary' : ''}" type="button" data-action="repair-tool" data-id="${esc(tool.id)}" ${canRepair ? '' : 'disabled'}>修理</button>`;
        return `<article class="tool-belt-item ${durability <= 0 ? 'is-broken' : ''} ${full ? 'is-full' : ''}">
            <div class="tool-belt-head">
                <div class="emoji-tile" aria-hidden="true">${tool.icon}</div>
                <div class="tool-belt-copy">
                    <div class="title-line">
                        <h3>${esc(tool.name)}</h3>
                        ${durability <= 0 ? '<span class="tag tag-waiting">已损坏</span>' : ''}
                    </div>
                    <p>${esc(tool.family)} · 耐久 ${fmt(durability)} / ${tool.maxDurability}</p>
                </div>
                ${actionHtml}
            </div>
            <div class="meter tool-meter"><span class="meter-fill" style="width:${pct.toFixed(1)}%"></span></div>
            <div class="craft-tools-row"><span>修理成本</span>${costHtml}</div>
        </article>`;
    }).join('');
    return `<section class="tool-belt-section">
        <div class="section-bar">
            <h3>随身工具</h3>
            <span>${entries.length} 件 · ${broken > 0 ? `${broken} 件损坏` : '全部可用'} · 采集/制作开始时消耗耐久</span>
        </div>
        <div class="tool-belt-grid">${cards}</div>
    </section>`;
}

function craftingStationHtml(station, recipes) {
    const available = craftingStationAvailable(station);
    const reason = craftingStationUnavailableReason(station);
    return `<section class="craft-station ${available ? '' : 'is-locked'}">
        <div class="craft-station-head">
            <div class="emoji-tile" aria-hidden="true">${station.icon}</div>
            <div class="craft-station-copy">
                <div class="title-line">
                    <h3>${esc(station.name)}</h3>
                    ${available ? '' : '<span class="tag">未开放</span>'}
                </div>
                <p>${esc(station.description)}${reason ? ` · ${esc(reason)}` : ''}</p>
            </div>
        </div>
        <div class="craft-grid">${recipes.map((recipe) => craftCardHtml(recipe, station)).join('')}</div>
    </section>`;
}

function craftCardHtml(recipe, station) {
    const unlocked = isUnlocked(recipe.requiredAge);
    const available = unlocked && craftingStationAvailable(station);
    const active = app.state.activeCraftingId === recipe.id;
    const firstOutput = Object.keys(recipe.outputs || {})[0];
    const firstTool = (recipe.toolOutputs || [])[0];
    const outputIcon = app.maps.resources.get(firstOutput)?.icon
        || app.maps.tools.get(firstTool)?.icon || '🧰';
    const missingTools = missingToolRequirements(recipe);
    const waitingForTool = active && Number(app.state.craftingProgressMillis || 0) === 0
        && missingTools.length > 0;
    let footer;
    if (active && waitingForTool) {
        footer = '<div class="craft-current-note"><span class="tag tag-waiting">等待工具</span><span>修理或制作工具后继续</span></div>';
    } else if (active) {
        footer = '<div class="craft-current-note"><span class="tag tag-live"><i></i>正在制作</span><span>进度见上方当前制作</span></div>';
    } else if (available && missingTools.length === 0) {
        footer = `<button class="btn btn-primary btn-block" type="button" data-action="select-crafting" data-id="${esc(recipe.id)}">开始制作</button>`;
    } else if (available) {
        footer = '<div class="locked-note"><span>工具未备</span>先在「随身工具」制作或修理所需工具</div>';
    } else {
        const reason = !unlocked ? `进入「${ageOf(recipe.requiredAge).name}」后解锁` : craftingStationUnavailableReason(station);
        footer = `<div class="locked-note"><span>${unlocked ? '需制作站' : '未解锁'}</span>${esc(reason)}</div>`;
    }
    return `<article class="craft-card ${active ? 'is-active' : ''} ${available ? '' : 'is-locked'}">
        <div class="craft-card-head">
            <div class="emoji-tile" aria-hidden="true">${outputIcon}</div>
            <div class="craft-card-copy">
                <div class="title-line"><h3>${esc(recipe.name)}</h3></div>
                <p>${esc(recipe.description)}</p>
            </div>
        </div>
        ${recipeFlow(recipe)}
        <div class="craft-tools-row"><span>工具要求</span>${toolRequirementChips(recipe)}</div>
        <div class="card-footer">${footer}</div>
    </article>`;
}

function agesView() {
    const shownMilestones = app.catalog.milestones.filter((milestone) =>
        isUnlocked(milestone.requiredAge) || app.state.claimedMilestones.includes(milestone.id));
    const current = currentAge();
    return viewHead('把手工交给机器', '时代里程碑',
        '每个时代都需要一座标志性的造物来确认。条件达成后由你亲手翻开下一篇。',
        '当前篇章', `第 ${current.order + 1} 章`, ` · ${current.name}`)
        + `<div class="section-bar">
            <h3>时代长阶</h3>
            <span>当前：${esc(current.name)} · 后续篇章 ${app.catalog.ages.length - current.order - 1} 个</span>
        </div>
        <div class="age-timeline">${app.catalog.ages.map(ageTimelineHtml).join('')}</div>
        <div class="section-bar section-gap">
            <h3>当前可见里程碑</h3>
            <span>达成后手动领取 · 领取会立即改变时代与解锁</span>
        </div>
        <div class="milestone-list">${shownMilestones.map(milestoneCardHtml).join('')}</div>
        <div class="tip-strip">
            <span class="tip-mark">后续</span>
            <p>当前内容包到蒸汽时代为止。下一时代只需追加一个内容包（时代、资源、设备、配方、里程碑），就能沿用既有存档与界面，无需改动引擎。</p>
        </div>`;
}

function ageTimelineHtml(age) {
    const current = currentAge();
    const status = age.order < current.order ? 'past' : age.order === current.order ? 'current' : 'future';
    const statusLabel = status === 'past' ? '已完成' : status === 'current' ? '当前时代' : '尚未抵达';
    const unlockedThings = [
        ...app.catalog.actions.filter((action) => action.requiredAge === age.id)
            .map((action) => ({ icon: action.icon, name: action.name })),
        ...app.catalog.buildings.filter((building) => building.requiredAge === age.id)
            .map((building) => ({ icon: building.icon, name: building.name })),
    ];
    const recipeCount = app.catalog.recipes.filter((recipe) => recipe.requiredAge === age.id).length;
    const chips = unlockedThings.map((thing) =>
        `<span class="unlock-chip"><span aria-hidden="true">${thing.icon}</span>${esc(thing.name)}</span>`).join('')
        + (recipeCount ? `<span class="unlock-chip unlock-count">新配方 ×${recipeCount}</span>` : '');
    return `<article class="age-step age-${esc(age.id)} is-${status}">
        <div class="age-node" aria-hidden="true">${status === 'past' ? '✓' : age.icon}</div>
        <div class="age-body">
            <div class="age-meta">
                <span class="eyebrow">第 ${age.order + 1} 章</span>
                <span class="age-state is-${status}">${statusLabel}</span>
            </div>
            <h3><span aria-hidden="true">${age.icon}</span> ${esc(age.name)}</h3>
            <p>${esc(age.summary)}</p>
            ${chips ? `<div class="unlock-line"><span class="unlock-label">解锁</span><div class="unlock-chips">${chips}</div></div>` : ''}
        </div>
    </article>`;
}

function milestoneCardHtml(milestone) {
    const claimed = app.state.claimedMilestones.includes(milestone.id);
    const complete = milestone.requirements.every((requirement) => requirementDetails(requirement).ok);
    const status = claimed ? 'claimed' : complete ? 'ready' : 'active';
    const target = milestone.advancesToAge ? ageOf(milestone.advancesToAge) : null;
    let actionHtml;
    if (claimed) {
        actionHtml = '<span class="claimed-mark"><span aria-hidden="true">✓</span> 已领取</span>';
    } else if (complete) {
        actionHtml = `<button class="btn btn-primary" type="button" data-action="claim-milestone" data-id="${esc(milestone.id)}">
            ${target ? `迈入${esc(target.name)}` : '领取里程碑'}
        </button>`;
    } else {
        actionHtml = '<button class="btn" type="button" disabled>尚未达成</button>';
    }
    return `<article class="milestone-card is-${status} ${target ? `age-${esc(target.id)}` : ''}">
        <div class="milestone-head">
            <div class="emoji-tile" aria-hidden="true">${milestone.icon}</div>
            <div class="milestone-copy">
                <div class="title-line">
                    <h3>${esc(milestone.name)}</h3>
                    <span class="tag tag-${status}">${claimed ? '已领取' : complete ? '条件达成' : '进行中'}</span>
                </div>
                <p>${esc(milestone.description)}</p>
            </div>
        </div>
        <div class="requirements">${milestone.requirements.map((requirement) => requirementRowHtml(requirement)).join('')}</div>
        <div class="milestone-foot">
            <span class="milestone-target">${target ? `推进至「${esc(target.name)}」` : '篇章目标 · 不改变当前时代'}</span>
            ${actionHtml}
        </div>
    </article>`;
}

function questBookView() {
    const quests = visibleQuests();
    const mains = sortedQuests(quests.filter((quest) => quest.main));
    const optionals = sortedQuests(quests.filter((quest) => !quest.main));
    const claimedCount = quests.filter(questClaimed).length;
    const readyCount = quests.filter((quest) => !questClaimed(quest) && questComplete(quest)).length;
    const next = nextMainQuest();
    const nextBanner = next
        ? `<div class="quest-next-banner" id="quest-next-banner">
            <div class="emoji-tile" aria-hidden="true">${next.icon}</div>
            <div class="quest-next-copy">
                <span class="eyebrow">${questComplete(next) ? '主线下一步 · 奖励可领取' : '主线下一步'}</span>
                <h3>${esc(next.name)}</h3>
                <p>${esc(next.description)}</p>
            </div>
            <button class="link-btn" type="button" data-quest-jump="${esc(next.id)}">查看此任务 ↓</button>
        </div>`
        : `<div class="quest-next-banner is-complete" id="quest-next-banner">
            <div class="quest-next-copy"><span class="eyebrow">主线已全部领取</span>
            <h3>当前篇章的主线任务已清空</h3><p>可以领取下一项时代里程碑，或继续完成可选的支线任务。</p></div>
        </div>`;
    return viewHead('任务书', '下一步做什么', '主线任务按顺序提示，可选任务可以并行推进。完成条件后手动领取一次性奖励；已领取的任务不会再次发放奖励。',
        '已领取', `${claimedCount} / ${quests.length}`)
        + `<div class="hint-strip">
            <span class="hint-mark">任务</span>
            <p>主线下一步会自动显示在右侧栏。当前有 ${readyCount} 项可领取、${quests.length - claimedCount - readyCount} 项仍在进行；任务奖励与时代里程碑互不替代。</p>
        </div>`
        + nextBanner
        + `<section class="quest-section">
            <div class="section-bar"><h3>主线任务</h3><span>按顺序推进 · ${mains.length} 项</span></div>
            <div class="milestone-list quest-list">${mains.map(questCardHtml).join('')}</div>
        </section>
        <section class="quest-section">
            <div class="section-bar"><h3>可选任务</h3><span>不阻断主线 · 一次性小奖励</span></div>
            <div class="milestone-list quest-list">${optionals.map(questCardHtml).join('')}</div>
        </section>`;
}

function questCardHtml(quest) {
    const claimed = questClaimed(quest);
    const complete = questComplete(quest);
    const status = claimed ? 'claimed' : complete ? 'ready' : 'active';
    const statusLabel = claimed ? '已领取' : complete ? '条件达成' : '进行中';
    const actionHtml = claimed
        ? '<span class="claimed-mark"><span aria-hidden="true">✓</span> 已领取</span>'
        : complete
            ? `<button class="btn btn-primary btn-small" type="button" data-action="claim-quest" data-id="${esc(quest.id)}">领取奖励</button>`
            : '<button class="btn btn-small" type="button" disabled>进行中</button>';
    return `<article class="milestone-card quest-card is-${status}" data-quest-id="${esc(quest.id)}">
        <div class="milestone-head">
            <div class="emoji-tile" aria-hidden="true">${quest.icon}</div>
            <div class="milestone-copy">
                <div class="title-line">
                    <h3>${esc(quest.name)}</h3>
                    <span class="tag tag-${status}">${statusLabel}</span>
                    <span class="tag">${quest.main ? '主线' : '可选'}</span>
                </div>
                <p>${esc(quest.description)}</p>
            </div>
        </div>
        <div class="requirements">${(quest.requirements || []).map((requirement) => requirementRowHtml(requirement)).join('')}</div>
        <div class="quest-foot">
            <div class="quest-rewards"><span class="eyebrow">一次性奖励</span><div class="io-group">${amountChips(quest.rewards)}</div></div>
            ${actionHtml}
        </div>
    </article>`;
}

// ---------------------------------------------------------------------------
// 右侧栏：当前焦点、材料库、下一目标
// ---------------------------------------------------------------------------

function renderSidebar() {
    const age = currentAge();
    const key = `${age.id}|${app.tab}|${app.state.claimedMilestones.length}`;
    for (const button of appRoot.querySelectorAll('.nav-item')) {
        const active = button.dataset.nav === app.tab;
        button.classList.toggle('is-active', active);
        if (active) {
            button.setAttribute('aria-current', 'page');
        } else {
            button.removeAttribute('aria-current');
        }
    }
    if (key === app.sidebarKey) {
        return;
    }
    app.sidebarKey = key;
    const ageBox = document.getElementById('sidebar-age');
    if (ageBox) {
        ageBox.innerHTML = `
            <span class="age-card-icon" aria-hidden="true">${age.icon}</span>
            <span class="age-card-copy">
                <small>当前时代 · 第 ${age.order + 1} 章</small>
                <strong>${esc(age.name)}</strong>
                <em>查看时代目标 →</em>
            </span>`;
    }
}

function renderTopbar() {
    const meta = document.getElementById('topbar-meta');
    if (meta) {
        const cap = fmtDuration(app.catalog.offlineCapSeconds * 1000);
        meta.textContent = `挂机效率 100% · 离线上限 ${cap}`;
    }
    const sync = document.getElementById('sync-time');
    if (sync) {
        sync.textContent = `同步于 ${fmtClock(app.state.serverTimeEpochMillis)}`;
    }
}

function renderRail(force = true) {
    const rail = document.getElementById('right-rail');
    if (!rail) {
        return;
    }
    if (!force && document.activeElement && rail.contains(document.activeElement)) {
        return;
    }
    rail.innerHTML = railHtml();
}

function railHtml() {
    return focusCardHtml() + nextQuestCardHtml() + bankCardHtml() + goalCardHtml();
}

function focusCardHtml() {
    const action = app.state.activeActionId ? app.maps.actions.get(app.state.activeActionId) : null;
    let focus;
    if (action) {
        const waitingForTool = app.state.actionProgressMillis === 0
            && missingToolRequirements(action).length > 0;
        const pct = waitingForTool ? 0 : progressPct(action.durationMillis, app.state.actionProgressMillis);
        focus = `<div class="focus-main">
                <div class="emoji-tile" aria-hidden="true">${action.icon}</div>
                <div class="focus-copy">
                    <h3>${esc(action.name)}</h3>
                    <p>每次获得 <span class="focus-yield">${amountChips(action.outputs)}</span></p>
                </div>
            </div>
            <div class="meter" aria-label="手工行动进度">
                <span class="meter-fill" data-progress-kind="action" style="width:${pct.toFixed(2)}%"></span>
            </div>
            <div class="meter-caption">
                <span>${waitingForTool ? '等待可用工具' : '下一轮收获'}</span>
                <span data-remaining-kind="action">${waitingForTool ? '等待工具' : esc(remainingText(action.durationMillis, app.state.actionProgressMillis))}</span>
            </div>`;
    } else {
        focus = `<p class="empty-focus">还没有选择手工行动。先让双手动起来，第一炉炭火才有原料。</p>
            <button class="btn btn-primary btn-small" type="button" data-tab="actions">去选择行动</button>`;
    }
    const running = app.state.machines.filter((machine) => machine.enabled && machine.active).length;
    const paused = app.state.machines.filter((machine) => !machine.enabled).length;
    const summary = app.state.machines.length === 0
        ? '尚未建厂'
        : `${running} 台运转中${paused ? ` · ${paused} 台暂停` : ''}`;
    return `<section class="rail-card focus-card">
        <div class="rail-head">
            <span class="eyebrow">此刻</span>
            <span class="live-chip"><i></i>LIVE</span>
        </div>
        ${focus}
        <div class="focus-foot">
            <span>设备</span>
            <strong>${summary}</strong>
        </div>
    </section>`;
}

function nextQuestCardHtml() {
    const quest = nextMainQuest();
    if (!quest) {
        return `<section class="rail-card next-quest-card is-complete" id="rail-next-quest">
            <div class="rail-head"><span class="eyebrow">下一步 · 任务书</span></div>
            <p class="next-quest-empty">当前时代的主线任务已全部领取，可继续做可选任务或推进时代里程碑。</p>
            <button class="link-btn goal-link" type="button" data-tab="quests">查看任务书 →</button>
        </section>`;
    }
    const complete = questComplete(quest);
    const requirements = (quest.requirements || []).map((requirement) => requirementRowHtml(requirement, true)).join('');
    return `<section class="rail-card next-quest-card ${complete ? 'is-ready' : ''}" id="rail-next-quest">
        <div class="rail-head">
            <span class="eyebrow">下一步 · 主线任务</span>
            <span class="tag ${complete ? 'tag-ready' : ''}">${complete ? '奖励可领取' : `主线 ${String(quest.order).padStart(2, '0')}`}</span>
        </div>
        <div class="next-quest-main">
            <div class="emoji-tile" aria-hidden="true">${quest.icon}</div>
            <div class="next-quest-copy">
                <h3>${esc(quest.name)}</h3>
                <p>${esc(quest.description)}</p>
            </div>
        </div>
        <div class="goal-reqs">${requirements}</div>
        ${complete ? `<button class="btn btn-primary btn-small next-quest-claim" type="button" data-action="claim-quest" data-id="${esc(quest.id)}">领取奖励</button>` : ''}
        <button class="link-btn goal-link" type="button" data-tab="quests">查看任务书 →</button>
    </section>`;
}

function bankCardHtml() {
    const resources = app.catalog.resources;
    const owned = resources.filter((resource) => stock(resource.id) > 0).length;
    const items = resources.map((resource) => {
        const amount = stock(resource.id);
        const total = produced(resource.id);
        const tip = `${resource.name}：${resource.description} 库存 ${exactLocale(amount)}，累计产出 ${exactLocale(total)}。`;
        return `<div class="bank-item ${amount === 0 ? 'is-empty' : ''}" title="${esc(tip)}">
            <span class="bank-emoji" aria-hidden="true">${resource.icon}</span>
            <span class="bank-name">${esc(resource.name)}</span>
            <span class="bank-count">${fmt(amount)}</span>
        </div>`;
    }).join('');
    return `<section class="rail-card bank-card">
        <div class="rail-head">
            <span class="eyebrow">材料库</span>
            <span class="rail-note">${owned} / ${resources.length} 种入库</span>
        </div>
        <div class="bank-grid">${items}</div>
    </section>`;
}

function goalCardHtml() {
    const next = nextAge();
    let goal;
    let hint;
    if (next) {
        goal = app.catalog.milestones.find((milestone) => milestone.advancesToAge === next.id) ?? null;
        hint = `下一站 · 第 ${next.order + 1} 章`;
    } else {
        goal = app.catalog.milestones.find((milestone) =>
            !app.state.claimedMilestones.includes(milestone.id) && milestone.requiredAge === app.state.ageId) ?? null;
        hint = '当前版本 · 终章目标';
    }
    if (!goal) {
        return `<section class="rail-card goal-card">
            <div class="rail-head"><span class="eyebrow">${hint}</span></div>
            <div class="goal-done">
                <span class="goal-done-mark" aria-hidden="true">✦</span>
                <div><h3>这一段路已走完</h3><p>蒸汽时代已经抵达。后续工业篇章等待新的内容包。</p></div>
            </div>
            <button class="link-btn goal-link" type="button" data-tab="ages">回看时代长阶 →</button>
        </section>`;
    }
    const requirements = goal.requirements.map((requirement) => requirementRowHtml(requirement, true)).join('');
    const target = goal.advancesToAge ? ageOf(goal.advancesToAge) : null;
    return `<section class="rail-card goal-card ${target ? `age-${esc(target.id)}` : ''}">
        <div class="rail-head">
            <span class="eyebrow">${hint}</span>
            ${target ? `<span class="goal-age-icon" aria-hidden="true">${target.icon}</span>` : ''}
        </div>
        <h3 class="goal-title">${esc(goal.name)}${target ? ` <span>→ ${esc(target.name)}</span>` : ''}</h3>
        <p class="goal-desc">${esc(goal.description)}</p>
        <div class="goal-reqs">${requirements}</div>
        <button class="link-btn goal-link" type="button" data-tab="ages">查看时代里程碑 →</button>
    </section>`;
}

// ---------------------------------------------------------------------------
// 渲染入口与进度插值
// ---------------------------------------------------------------------------

function renderMain() {
    const main = document.getElementById('main');
    if (!main) {
        return;
    }
    if (app.tab === 'workshop') {
        main.innerHTML = workshopView();
    } else if (app.tab === 'crafting' && hasCraftingContent()) {
        main.innerHTML = craftingView();
    } else if (app.tab === 'quests') {
        main.innerHTML = questBookView();
    } else if (app.tab === 'ages') {
        main.innerHTML = agesView();
    } else {
        main.innerHTML = actionsView();
    }
    main.dataset.view = app.tab;
}

function renderAll() {
    if (!app.state) {
        return;
    }
    renderSidebar();
    renderTopbar();
    renderMain();
    renderRail(true);
    syncModalWithState();
    updateProgressBars();
}

function canRefreshMainDuringPoll() {
    if (app.busy || app.modalKind) {
        return false;
    }
    const active = document.activeElement;
    const main = document.getElementById('main');
    // main 自身获得焦点（切换页面后的可访问性处理）不算用户正在操作表单，仍应刷新。
    return !(active && active !== document.body && active !== main && main && main.contains(active));
}

function renderPassive() {
    if (!app.state) {
        return;
    }
    renderSidebar();
    renderTopbar();
    renderRail(false);
    syncModalWithState();
    if (canRefreshMainDuringPoll()) {
        renderMain();
    }
    updateProgressBars();
}

function updateProgressBars() {
    if (!app.state || !app.maps) {
        return;
    }
    const elapsed = Math.max(0, performance.now() - app.receivedAt);
    const state = app.state;
    const action = state.activeActionId ? app.maps.actions.get(state.activeActionId) : null;
    const actionWaitingForTool = Boolean(action && Number(state.actionProgressMillis || 0) === 0
        && missingToolRequirements(action).length > 0);
    const actionProgress = action && !actionWaitingForTool ? state.actionProgressMillis + elapsed : 0;
    const actionPct = action && !actionWaitingForTool ? progressPct(action.durationMillis, actionProgress) : 0;
    const crafting = state.activeCraftingId ? app.maps.craftingRecipes.get(state.activeCraftingId) : null;
    const craftingStarted = Boolean(crafting && Number(state.craftingProgressMillis || 0) > 0);
    const craftingProgress = craftingStarted ? state.craftingProgressMillis + elapsed : 0;
    const craftingPct = craftingStarted ? progressPct(crafting.durationMillis, craftingProgress) : 0;
    const machinePct = new Map();
    const machineRemaining = new Map();
    for (const machine of state.machines) {
        if (!machine.active || !machine.recipeId) {
            continue;
        }
        const recipe = app.maps.recipes.get(machine.recipeId);
        if (!recipe) {
            continue;
        }
        const progress = machine.enabled ? machine.progressMillis + elapsed : machine.progressMillis;
        machinePct.set(machine.id, progressPct(recipe.durationMillis, progress));
        machineRemaining.set(machine.id, remainingText(recipe.durationMillis, progress));
    }
    for (const el of document.querySelectorAll('[data-progress-kind="action"]')) {
        el.style.width = `${actionPct.toFixed(2)}%`;
    }
    for (const el of document.querySelectorAll('[data-remaining-kind="action"]')) {
        if (action) {
            el.textContent = actionWaitingForTool
                ? '等待工具' : remainingText(action.durationMillis, actionProgress);
        }
    }
    for (const el of document.querySelectorAll('[data-progress-kind="craft"]')) {
        el.style.width = `${craftingPct.toFixed(2)}%`;
    }
    for (const el of document.querySelectorAll('[data-remaining-kind="craft"]')) {
        if (crafting) {
            el.textContent = craftingStarted
                ? remainingText(crafting.durationMillis, craftingProgress) : '待启动';
        }
    }
    for (const el of document.querySelectorAll('[data-progress-kind="machine"]')) {
        const pct = machinePct.get(el.dataset.machineId);
        if (pct !== undefined) {
            el.style.width = `${pct.toFixed(2)}%`;
        }
    }
    for (const el of document.querySelectorAll('[data-remaining-kind="machine"]')) {
        const text = machineRemaining.get(el.dataset.machineId);
        if (text !== undefined) {
            el.textContent = text;
        }
    }
}

function setTab(tab) {
    if (!tabIsAvailable(tab) || app.tab === tab) {
        return;
    }
    app.tab = tab;
    window.history.replaceState(null, '', `#${tab}`);
    renderSidebar();
    renderMain();
    updateProgressBars();
    window.scrollTo({ top: 0, behavior: scrollBehavior() });
    document.getElementById('main')?.focus({ preventScroll: true });
}

// ---------------------------------------------------------------------------
// 弹窗：离线报告、确认、玩法说明
// ---------------------------------------------------------------------------

function offlineModalHtml(report) {
    const gains = app.catalog.resources
        .filter((resource) => Number(report.gains[resource.id] || 0) > 0)
        .map((resource) => ({ resource, amount: Number(report.gains[resource.id]) }));
    const extra = Object.entries(report.gains)
        .filter(([id, amount]) => Number(amount) > 0 && !app.maps.resources.has(id));
    for (const [id, amount] of extra) {
        const tool = app.maps.tools.get(id);
        gains.push({
            resource: tool
                ? { id, name: tool.name, icon: tool.icon }
                : { id, name: id, icon: '•' },
            amount: Number(amount),
        });
    }
    const gainsHtml = gains.length
        ? `<div class="offline-gains-list">${gains.map(({ resource, amount }) =>
            `<div class="gain-tile"><span class="gain-icon" aria-hidden="true">${resource.icon}</span>
                <span class="gain-name">${esc(resource.name)}</span>
                <strong>+${fmt(amount)}</strong></div>`).join('')}</div>`
        : '<p class="no-gains">这一轮没有新增物资；可能是还没有启用行动与设备，或者设备缺少原料而待机。</p>';
    const capped = report.capped
        ? `<div class="notice notice-warn">
                <span class="notice-icon" aria-hidden="true">⌛</span>
                <div><strong>已触及离线结算上限</strong>
                    <p>离开 ${esc(fmtDuration(report.awayMillis))}，实际计入 ${esc(fmtDuration(report.creditedMillis))}；超出上限的 ${esc(fmtDuration(report.skippedMillis))} 没有计入产出。</p>
                </div>
            </div>`
        : '';
    return `<div class="modal-backdrop" data-modal-backdrop>
        <section class="modal-card offline-card" role="dialog" aria-modal="true" aria-labelledby="offline-title" tabindex="-1">
            <div class="offline-moon" aria-hidden="true">🌙</div>
            <p class="eyebrow">欢迎回来</p>
            <h2 id="offline-title">炉火没有熄灭</h2>
            <p class="modal-lede">你离开了 <strong>${esc(fmtDuration(report.awayMillis))}</strong>。期间，手工行动与设备仍按 100% 效率运转，已结算 <strong>${esc(fmtDuration(report.creditedMillis))}</strong>。</p>
            ${capped}
            <div class="offline-gains">
                <div class="offline-gains-head"><span>入库物资</span><small>本次离线结算的新增</small></div>
                ${gainsHtml}
            </div>
            <button class="btn btn-primary btn-wide" type="button" data-action="ack-offline" data-autofocus>收下物资，继续挂机</button>
        </section>
    </div>`;
}

function helpModalHtml() {
    const cap = fmtDuration(app.catalog.offlineCapSeconds * 1000);
    return `<div class="modal-backdrop" data-modal-backdrop>
        <section class="modal-card help-card" role="dialog" aria-modal="true" aria-labelledby="help-title" tabindex="-1">
            <button class="modal-close" type="button" data-action="close-modal" aria-label="关闭玩法说明">×</button>
            <p class="eyebrow">玩法说明</p>
            <h2 id="help-title">把双手交给机器</h2>
            <div class="help-grid">
                <article><span class="help-number">01</span><h3>采集、打制与工具</h3><p>伐木、挖取沙砾、取沙、挖黏土、采石、拾矿会自动循环；同一时间只进行一项。在「手工制作」把三捧沙砾打成一块燧石，原木劈成木板、木棍；工具在采集/制作周期开始时扣耐久，损坏后可以修理。研钵把沙砾出燧石提升到 2:1；熔炉用木材作燃料，炼铜锡、烧砖与焦炉砖。焦炉砖可搭焦炉，干馏木炭并收集杂酚油、炼焦煤；杂酚油加木棍与纤维可扎火把。铜锭、燧石、木板与木棍还能做矿物探测器，缩短铜锡小矿/矿脉的采集周期。</p></article>
                <article><span class="help-number">02</span><h3>建工作台与设备，选择配方</h3><p>在工坊建工作台，解锁木制/燧石工具与更快的劈板配方；设备从共享材料库扣输入，完成周期后入库输出，原料不足就待机，可暂停、继续或多台并行。冶炼炉以熔岩为燃料：矿石一份熔成一份熔融金属（不翻倍），3 熔融铜 + 1 熔融锡合金成 4 熔融青铜，再倒入模具浇铸；黏土锭模一次性消耗，石质锭模需持有但不消耗。进入青铜时代后，可在工作台用铁锭制作铁锤/铁锉/铁锯/铁螺丝刀/铁扳手/铁剪；它们分别作为锤锻铁板、锉制铁棒、锯制铁齿轮、攻制铁螺丝、组装铁框架、剪制铁丝的工具条件，每次使用消耗 1 点耐久。</p></article>
                <article><span class="help-number">03</span><h3>领取里程碑，进入下一时代</h3><p>时代里程碑列出明确的时代推进条件。达成后手动领取，立即解锁新行动、设备和配方。荒野手作的收束条件是建起冶炼炉并累计铸出 4 块青铜锭；旧线的炭窑/粗炼炉/青铜工坊不再计入。当前内容包从荒野手作推进到青铜、蒸汽时代，再到蒸汽核心。</p></article>
                <article><span class="help-number">04</span><h3>任务书与下一步</h3><p>「任务书」把主线任务按顺序列出，右侧栏也会始终显示下一步主线及其条件；可选任务可以和主线同时推进。条件达成后手动领取一次性奖励；已领取的任务不会再次发放奖励。任务奖励只增加材料，不会替代时代里程碑。</p></article>
                <article><span class="help-number">05</span><h3>关掉页面也会继续</h3><p>进度按本地服务的最后一次同步向前结算，离线效率 100%，最多计入 ${esc(cap)}。超过上限的时长会跳过，并在回来时明确告诉你。</p></article>
            </div>
            <p class="modal-footnote">快捷操作：按左侧导航的数字键切换页面；每次成功操作后自动存档。原始设计借鉴放置类型与长流程工业游戏的节奏，不使用它们的素材或文本。</p>
            <div class="modal-actions"><button class="btn btn-primary" type="button" data-action="close-modal" data-autofocus>知道了</button></div>
        </section>
    </div>`;
}

function confirmModalHtml(title, body, confirmLabel) {
    return `<div class="modal-backdrop" data-modal-backdrop>
        <section class="modal-card confirm-card" role="dialog" aria-modal="true" aria-labelledby="confirm-title" tabindex="-1">
            <p class="eyebrow">需要确认</p>
            <h2 id="confirm-title">${esc(title)}</h2>
            <p class="modal-lede">${esc(body)}</p>
            <div class="modal-actions">
                <button class="btn" type="button" data-action="cancel-modal">先不切换</button>
                <button class="btn btn-primary" type="button" data-action="confirm-modal" data-autofocus>${esc(confirmLabel)}</button>
            </div>
        </section>
    </div>`;
}

function focusModal() {
    const target = modalRoot.querySelector('[data-autofocus]') || modalRoot.querySelector('.modal-card');
    target?.focus({ preventScroll: true });
}

function openHelpModal() {
    if (app.modalKind) {
        return;
    }
    app.lastFocus = document.activeElement;
    app.modalKind = 'help';
    modalRoot.innerHTML = helpModalHtml();
    document.body.classList.add('modal-open');
    focusModal();
}

function openConfirm(title, body, confirmLabel, callback) {
    if (app.modalKind) {
        return;
    }
    app.lastFocus = document.activeElement;
    app.modalKind = 'confirm';
    app.confirmCallback = callback;
    modalRoot.innerHTML = confirmModalHtml(title, body, confirmLabel);
    document.body.classList.add('modal-open');
    focusModal();
}

function closeModalInternal() {
    const previous = app.lastFocus;
    app.modalKind = null;
    app.confirmCallback = null;
    app.lastFocus = null;
    modalRoot.innerHTML = '';
    document.body.classList.remove('modal-open');
    if (previous && previous.isConnected) {
        previous.focus({ preventScroll: true });
    }
}

function closeUserModal() {
    if (!app.modalKind || app.modalKind === 'offline') {
        return;
    }
    closeModalInternal();
    queueMicrotask(syncModalWithState);
}

function syncModalWithState() {
    const report = app.state?.offlineReport;
    if (!report) {
        app.offlineShownKey = null;
        if (app.modalKind === 'offline') {
            closeModalInternal();
        }
        return;
    }
    if (app.modalKind) {
        return;
    }
    const key = `${report.awayMillis}:${report.creditedMillis}:${JSON.stringify(report.gains)}`;
    if (app.offlineShownKey === key) {
        return;
    }
    app.offlineShownKey = key;
    app.lastFocus = document.activeElement;
    app.modalKind = 'offline';
    modalRoot.innerHTML = offlineModalHtml(report);
    document.body.classList.add('modal-open');
    focusModal();
}

// ---------------------------------------------------------------------------
// 用户输入
// ---------------------------------------------------------------------------

async function handleClick(event) {
    const tabEl = event.target.closest('[data-tab]');
    if (tabEl && appRoot.contains(tabEl)) {
        event.preventDefault();
        setTab(tabEl.dataset.tab);
        return;
    }
    const questJump = event.target.closest('[data-quest-jump]');
    if (questJump && appRoot.contains(questJump)) {
        event.preventDefault();
        document.querySelector(`[data-quest-id="${questJump.dataset.questJump}"]`)
            ?.scrollIntoView({ behavior: scrollBehavior(), block: 'start' });
        return;
    }
    const el = event.target.closest('[data-action]');
    if (!el) {
        if (event.target.matches?.('[data-modal-backdrop]')) {
            closeUserModal();
        }
        return;
    }
    const action = el.dataset.action;
    if (action === 'retry-boot') {
        window.location.reload();
    } else if (action === 'show-help') {
        openHelpModal();
    } else if (action === 'close-modal' || action === 'cancel-modal') {
        closeUserModal();
    } else if (action === 'confirm-modal') {
        const callback = app.confirmCallback;
        closeModalInternal();
        queueMicrotask(syncModalWithState);
        if (callback) {
            await callback();
        }
    } else if (action === 'select-action') {
        const actionId = el.dataset.id;
        const current = app.state.activeActionId;
        if (current && current !== actionId && app.state.actionProgressMillis > 0) {
            const oldAction = app.maps.actions.get(current);
            openConfirm('切换手工行动？',
                `「${oldAction?.name || '当前行动'}」这一轮已经进行的进度会清零，不会保留到新的行动。`,
                '切换行动',
                () => sendCommand('/api/commands/select-action', { actionId }));
        } else {
            await sendCommand('/api/commands/select-action', { actionId });
        }
    } else if (action === 'select-crafting') {
        const recipeId = el.dataset.id;
        const current = app.state.activeCraftingId;
        if (current && current !== recipeId && app.state.craftingProgressMillis > 0) {
            const oldRecipe = app.maps.craftingRecipes.get(current);
            openConfirm('切换制作配方？',
                `「${oldRecipe?.name || '当前制作'}」本周期已扣除的原料与工具耐久不会退回；切换后新配方会从零开始。`,
                '切换制作',
                () => sendCommand('/api/commands/select-crafting', { recipeId }));
        } else {
            await sendCommand('/api/commands/select-crafting', { recipeId });
        }
    } else if (action === 'stop-crafting') {
        if (!app.state.activeCraftingId) {
            return;
        }
        if (app.state.craftingProgressMillis > 0) {
            openConfirm('停止当前制作？',
                '本周期已经扣除的原料与工具耐久不会退回。',
                '停止制作',
                () => sendCommand('/api/commands/stop-crafting', {}));
        } else {
            await sendCommand('/api/commands/stop-crafting', {});
        }
    } else if (action === 'repair-tool') {
        await sendCommand('/api/commands/repair-tool', { toolId: el.dataset.id });
    } else if (action === 'build') {
        await sendCommand('/api/commands/build', { buildingId: el.dataset.id });
    } else if (action === 'toggle-machine') {
        const machine = machineById(el.dataset.id);
        if (machine) {
            await sendCommand('/api/commands/set-enabled', { machineId: machine.id, enabled: !machine.enabled });
        }
    } else if (action === 'claim-milestone') {
        const oldAgeId = app.state.ageId;
        const beforeVisible = new Set(visibleQuests().map((quest) => quest.id));
        const nextState = await sendCommand('/api/commands/claim-milestone', { milestoneId: el.dataset.id });
        if (nextState && app.state.ageId !== oldAgeId) {
            const newQuests = visibleQuests().filter((quest) => !beforeVisible.has(quest.id));
            const unlockText = newQuests.length
                ? `！新解锁任务：${newQuests.map((quest) => `「${quest.name}」`).join('、')}`
                : '！';
            showToast(`进入「${currentAge().name}」${unlockText}`, 'info');
        }
    } else if (action === 'claim-quest') {
        const questId = el.dataset.id;
        const quest = app.maps.quests.get(questId);
        const beforeClaimed = new Set(app.state.claimedQuests || []);
        await sendCommand('/api/commands/claim-quest', { questId });
        if (quest && (app.state.claimedQuests || []).includes(questId) && !beforeClaimed.has(questId)) {
            const next = nextMainQuest();
            showToast(`已领取「${quest.name}」奖励：${rewardText(quest.rewards)}${next
                ? ` · 下一步：${next.name}` : ' · 主线已全部领取'}`, 'info');
        }
    } else if (action === 'ack-offline') {
        await sendCommand('/api/commands/ack-offline-report', {});
    }
}

async function handleChange(event) {
    const select = event.target.closest('select[data-machine-recipe]');
    if (!select) {
        return;
    }
    const machine = machineById(select.dataset.machineRecipe);
    if (!machine || machine.recipeId === select.value) {
        return;
    }
    const oldRecipe = app.maps.recipes.get(machine.recipeId);
    const newRecipe = app.maps.recipes.get(select.value);
    const newRecipeId = select.value;
    if (machine.active) {
        select.value = machine.recipeId ?? '';
        openConfirm('中断当前生产周期？',
            `「${oldRecipe?.name || '当前配方'}」本周期已经扣除的原料不会退回；切换为「${newRecipe?.name || '新配方'}」后，本轮进度会清零。`,
            '切换配方',
            () => sendCommand('/api/commands/set-recipe', { machineId: machine.id, recipeId: newRecipeId }));
    } else {
        await sendCommand('/api/commands/set-recipe', { machineId: machine.id, recipeId: newRecipeId });
    }
}

function handleKeydown(event) {
    if (event.key === 'Escape' && app.modalKind && app.modalKind !== 'offline') {
        closeUserModal();
        return;
    }
    if (app.modalKind || event.ctrlKey || event.metaKey || event.altKey) {
        return;
    }
    const tag = event.target?.tagName;
    if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') {
        return;
    }
    if (/^[1-9]$/.test(event.key)) {
        const tabs = visibleTabs();
        const index = Number(event.key) - 1;
        if (index < tabs.length) {
            setTab(tabs[index]);
        }
    }
}

appRoot.addEventListener('click', handleClick);
modalRoot.addEventListener('click', handleClick);
appRoot.addEventListener('change', handleChange);
document.addEventListener('keydown', handleKeydown);
document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible' && app.catalog) {
        refreshState();
    }
});
window.addEventListener('hashchange', () => {
    const tab = window.location.hash.replace(/^#/, '');
    if (tabIsAvailable(tab) && tab !== app.tab) {
        app.tab = tab;
        renderSidebar();
        renderMain();
        updateProgressBars();
    }
});

boot();
