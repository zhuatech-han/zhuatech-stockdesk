<script setup>
import { ref, computed, watch, nextTick } from "vue";
import RecordDrawer from "./RecordDrawer.vue";
import StatusText from "./StatusText.vue";
import {
  sections,
  cols,
  kinds,
  states,
  labels,
  display,
  numeric,
  project,
  signed,
} from "./records.js";
const user = ref(null),
  login = ref(""),
  pass = ref(""),
  error = ref(""),
  busy = ref(false),
  ready = ref(false),
  menu = ref(false);
const kind = ref("单据"),
  page = ref(1),
  rows = ref([]),
  total = ref(0),
  loading = ref(false),
  failure = ref(""),
  notice = ref(""),
  detail = ref(null);
const blank = () => ({ q: "", state: "", action: "", wid: "", day: "" });
const filters = ref(blank()),
  applied = ref(blank()),
  options = ref({ warehouses: [], items: [], suppliers: [] });
const editor = ref(),
  form = ref({}),
  origin = ref(null),
  scopes = ref([]),
  stock = ref(null),
  stockError = ref("");
const admin = computed(() => user.value?.kind === "admin");
const allowed = computed(() =>
  Object.keys(sections).filter(
    (k) => admin.value || !["仓管员", "操作审计"].includes(k),
  ),
);
const add = computed(() =>
  kind.value === "单据"
    ? "制单"
    : admin.value && ["商品", "供应商", "仓库", "仓管员"].includes(kind.value)
      ? kind.value
      : "",
);
const history = computed(() => ["单据", "流水"].includes(kind.value));
const inventory = computed(() => ["库存", "预警"].includes(kind.value));
const fields = computed(() => cols[kind.value]);
const caption = (k) =>
  ({
    target: "调入仓库",
    qty: kind.value === "单据" ? "单据数量" : "可用量",
    created: kind.value === "单据" ? "制单时间（北京）" : "时间（北京）",
    code: history.value
      ? "单号"
      : kind.value === "操作审计"
        ? "操作人"
        : kind.value === "仓管员"
          ? "账号"
          : "编码",
    name: kind.value === "操作审计" ? "操作" : "名称",
  })[k] || labels[k];
let epoch = 0,
  sequence = 0,
  lookup = 0;
function clear() {
  epoch++;
  sequence++;
  lookup++;
  user.value = null;
  detail.value = null;
  menu.value = false;
  editor.value?.close();
  rows.value = [];
  notice.value = "";
  pass.value = "";
  form.value = {};
  kind.value = "单据";
  filters.value = blank();
  options.value = { warehouses: [], items: [], suppliers: [] };
}
async function request(path, data) {
  const current = epoch;
  const response = await fetch("/api/" + path, {
    signal: AbortSignal.timeout(15000),
    method: data ? "POST" : "GET",
    headers: {
      "Content-Type": "application/json",
      "X-StockDesk": "1",
      ...(user.value ? { "X-Account": user.value.login } : {}),
    },
    body: data ? JSON.stringify(data) : null,
  }).catch(() => {
    throw Error(data ? "连接中断，请先核对原记录" : "网络异常，请重试");
  });
  const result = await response.json().catch(() => null);
  if (epoch !== current) throw Error("账号已切换");
  if (!response.ok || !result) {
    if (response.status === 401 && user.value) {
      clear();
      error.value = "会话已失效，请重新登录";
    }
    throw Error(
      result?.message ||
        (response.status === 429
          ? "请求频繁，请稍后重试"
          : "请求失败，请刷新核对"),
    );
  }
  return result;
}
async function auth(action) {
  if (busy.value) return;
  busy.value = true;
  error.value = "";
  try {
    if (action === "logout") {
      await request("logout", {});
      clear();
      return;
    }
    const u =
      action === "login"
        ? await request("login", { login: login.value, password: pass.value })
        : (await request("session")).user;
    clear();
    user.value = u;
    await search();
  } catch (e) {
    if (action !== "session" || e.message !== "请重新登录")
      error.value = e.message;
  } finally {
    ready.value = true;
    busy.value = false;
  }
}
auth("session");
async function load(n) {
  const token = ++sequence;
  loading.value = true;
  failure.value = "";
  try {
    const params = Object.fromEntries(
      Object.entries(applied.value).filter(([, v]) => v !== ""),
    );
    const [result, opts] = await Promise.all([
      request(
        "page?" + new URLSearchParams({ ...params, kind: kind.value, page: n }),
      ),
      request("options"),
    ]);
    if (token !== sequence) return;
    if (!result.rows.length && n > 1) return load(1);
    rows.value = result.rows;
    total.value = result.total;
    options.value = opts;
    page.value = n;
  } catch (e) {
    if (token === sequence) failure.value = e.message;
  } finally {
    if (token === sequence) loading.value = false;
  }
}
function search(reset = false) {
  if (reset) filters.value = blank();
  notice.value = "";
  applied.value = { ...filters.value };
  return load(1);
}
function go(k, q = "", wid = "") {
  menu.value = false;
  detail.value = null;
  kind.value = k;
  filters.value = { ...blank(), q, wid };
  search();
  window.scrollTo(0, 0);
}
const op = computed(() => form.value.op);
const action = computed(() => form.value.action);
const isReturn = computed(() => action.value?.endsWith("退货"));
const inputs = computed(() => {
  const common = origin.value ? ["name"] : ["code", "name"];
  switch (op.value) {
    case "制单":
      return [
        "code",
        ...(isReturn.value ? [] : ["action", "wid", "sku"]),
        ...({
          采购入库: ["supplier", "price"],
          销售出库: ["partner", "price"],
          仓间调拨: ["dest"],
        }[action.value] || []),
        "qty",
        "note",
      ];
    case "编辑":
      return ["qty", "note"];
    case "商品":
      return [...common, ...(origin.value ? [] : ["unit"]), "safety"];
    case "仓库":
      return [...common, "address"];
    case "供应商":
      return [...common, "contact"];
    case "仓管员":
      return ["login", "label", "password", "scope"];
    case "权限":
      return ["scope"];
    case "改密":
      return ["old", "password"];
    case "重置密码":
      return ["password"];
    default:
      return [];
  }
});
const choices = computed(() => ({
  wid: options.value.warehouses,
  dest: options.value.warehouses.filter((w) => w.id !== form.value.wid),
  sku: options.value.items,
  supplier: options.value.suppliers,
  action: kinds
    .slice(0, 2)
    .concat(kinds.slice(4))
    .map((name) => ({ name, id: name })),
}));
function start(what, r = null) {
  error.value = "";
  origin.value = r;
  stock.value = null;
  stockError.value = "";
  scopes.value = r?.scope?.split(",").map(Number) || [];
  const data = { op: what };
  if (what === "制单") {
    Object.assign(data, {
      code: "SD-" + Date.now() + "-" + Math.floor(1000 + Math.random() * 9000),
      action: r ? r.action.slice(0, 2) + "退货" : "采购入库",
      wid: r?.wid || options.value.warehouses[0]?.id || "",
      sku: r?.sku || "",
      supplier: "",
      dest: "",
      source: r?.id,
    });
  } else if (r) {
    Object.assign(data, { id: r.id, revision: r.revision });
    for (const k of [
      "qty",
      "note",
      "name",
      "safety",
      "contact",
      "address",
      "action",
      "wid",
      "sku",
    ])
      if (r[k] != null) data[k] = r[k];
  }
  form.value = data;
  editor.value.showModal();
  nextTick(() => editor.value.querySelector("input,select")?.focus());
}
watch(
  () => [form.value.wid, form.value.sku, form.value.action, form.value.op],
  lookupStock,
);
async function lookupStock() {
  const token = ++lookup;
  const { wid, sku } = form.value;
  stock.value = null;
  stockError.value = "";
  if (!wid || !sku || !["制单", "编辑", "过账"].includes(op.value)) return;
  try {
    const result = await request("page?kind=库存&wid=" + wid + "&sku=" + sku);
    if (token === lookup) stock.value = result.rows[0];
  } catch (e) {
    if (token === lookup) stockError.value = e.message;
  }
}
function close() {
  editor.value.close();
  form.value = {};
  error.value = "";
}
async function save() {
  if (busy.value) return;
  busy.value = true;
  error.value = "";
  const data = { ...form.value };
  if (inputs.value.includes("scope")) data.scope = scopes.value.join(",");
  if (op.value === "制单" && action.value === "盘点")
    data.base_rev = stock.value?.revision;
  try {
    await request("command", data);
    const fresh = op.value === "制单" || !origin.value,
      changed = op.value === "改密";
    close();
    detail.value = null;
    if (changed) {
      clear();
      error.value = "密码已修改，请重新登录";
      return;
    }
    if (fresh) await search(true);
    else await load(page.value);
    notice.value = data.op + "成功" + (data.code ? " · " + data.code : "");
  } catch (e) {
    error.value = e.message;
  } finally {
    busy.value = false;
  }
}
function commands(r) {
  if (kind.value === "单据") {
    if (r.state === "草稿") return ["过账", "编辑", "作废"];
    if (
      r.state === "已过账" &&
      ["采购入库", "销售出库"].includes(r.action) &&
      r.returned < r.qty
    )
      return ["退货"];
  }
  if (kind.value === "仓管员")
    return ["权限", r.state === "启用" ? "停用" : "启用", "重置密码"];
  if (add.value && kind.value !== "单据") return ["编辑"];
  if (inventory.value) return ["查流水"];
  return [];
}
function run(a, r) {
  if (a === "查流水") return go("流水", r.code, r.wid);
  start(
    a === "退货"
      ? "制单"
      : a === "编辑" && kind.value !== "单据"
        ? kind.value
        : a,
    r,
  );
}
const title = computed(() =>
  op.value === "制单"
    ? isReturn.value
      ? action.value
      : "新建单据"
    : op.value === "权限"
      ? "调整仓库权限"
      : op.value === "改密"
        ? "修改密码"
        : (["商品", "仓库", "供应商", "仓管员"].includes(op.value)
            ? origin.value
              ? "编辑"
              : "新增"
            : "") + op.value,
);
const warning = computed(
  () =>
    ({
      过账: "确认过账并更新库存？过账后单据不可修改。",
      作废: "确认作废此草稿？作废后不能过账。",
      停用: "停用后该账号将无法登录。",
      启用: "启用后该账号可访问授权仓库。",
    })[op.value],
);
const sizes = {
  login: 32,
  label: 40,
  password: 72,
  old: 72,
  code: 32,
  name: 60,
  address: 120,
  unit: 8,
  note: 120,
  partner: 80,
  contact: 80,
};
</script>
<template>
  <header class="topbar">
    <button
      v-if="user"
      class="menu-toggle"
      aria-label="菜单"
      :aria-expanded="menu"
      @click="menu = !menu"
    >
      <i class="next-icon next-icon-list next-medium"></i>
    </button>
    <a href="https://www.zhuatech.cn/" class="brand"
      >知华科技<span>进销存管理系统</span></a
    >
    <small class="version">StockDesk 1.0</small>
    <div class="spacer"></div>
    <template v-if="user"
      ><small>{{ user.label }}</small
      ><button class="link" @click="start('改密')">改密</button
      ><button class="link" :disabled="busy" @click="auth('logout')">
        退出
      </button></template
    >
  </header>
  <main v-if="!user" class="login-page">
    <form v-if="ready" class="login-content" @submit.prevent="auth('login')">
      <h1>登录进销存管理系统</h1>
      <label
        >账号<input
          v-model.trim="login"
          autocomplete="username"
          required
          maxlength="32"
      /></label>
      <label
        >密码<input
          v-model="pass"
          type="password"
          autocomplete="current-password"
          required
      /></label>
      <p v-if="error" role="alert">{{ error }}</p>
      <button class="primary" :disabled="busy">登录</button>
    </form>
    <p v-else>正在核实登录状态…</p>
  </main>
  <template v-else>
    <div v-if="menu" class="shade" @click="menu = false"></div>
    <nav class="sidebar" :class="{ open: menu }">
      <h2>仓库工作台</h2>
      <template v-for="k in allowed" :key="k"
        ><h3 v-if="k === '商品' || k === '仓管员'">
          {{ k === "商品" ? "基础资料" : "系统管理" }}
        </h3>
        <button :class="{ active: k === kind }" @click="go(k)">
          {{ sections[k] }}
        </button></template
      >
    </nav>
    <main class="workspace">
      <div class="breadcrumb">
        <button class="link" @click="go('单据')">工作台</button> /
        {{ sections[kind] }}
      </div>
      <div class="heading">
        <h1>{{ sections[kind] }}</h1>
        <button
          v-if="add"
          class="primary"
          :disabled="loading || !!failure"
          @click="start(add)"
        >
          {{ add === "制单" ? "新建单据" : "新增" + add }}
        </button>
      </div>
      <form class="filters" @submit.prevent="search()">
        <input
          v-model.trim="filters.q"
          aria-label="关键词"
          :placeholder="
            history
              ? '单号、商品名称或编码'
              : kind === '操作审计'
                ? '操作、账号或对象'
                : '名称或编码'
          "
          maxlength="100"
        />
        <select
          v-if="history || inventory"
          v-model="filters.wid"
          aria-label="仓库"
        >
          <option value="">全部仓库</option>
          <option v-for="w in options.warehouses" :key="w.id" :value="w.id">
            {{ w.name }}
          </option>
        </select>
        <select v-if="history" v-model="filters.action" aria-label="类型">
          <option value="">全部类型</option>
          <option v-for="a in kinds" :key="a">{{ a }}</option>
        </select>
        <select v-if="states[kind]" v-model="filters.state" aria-label="状态">
          <option value="">全部状态</option>
          <option v-for="s in states[kind]" :key="s">{{ s }}</option>
        </select>
        <input
          v-if="history || kind === '操作审计'"
          v-model="filters.day"
          type="date"
          aria-label="日期（北京时间）"
        />
        <div class="filter-actions">
          <button class="primary">查询</button
          ><button type="button" @click="search(true)">重置</button>
        </div>
      </form>
      <p v-if="notice" role="status">{{ notice }}</p>
      <p v-if="error && !op" role="alert">{{ error }}</p>
      <section class="results">
        <div v-if="loading" class="loading">正在加载…</div>
        <p v-else-if="failure" role="alert">
          未能读取{{ sections[kind] }} · {{ failure }}
          <button @click="load(page)">重试</button>
        </p>
        <div v-else-if="!rows.length" class="empty">
          <template v-if="Object.values(applied).some(Boolean)"
            >没有匹配记录
            <button class="link" @click="search(true)">
              重置条件
            </button></template
          >
          <template v-else>暂无{{ sections[kind] }}</template>
        </div>
        <template v-else>
          <div class="desktop-record-table">
            <table>
              <thead>
                <tr>
                  <th>
                    {{
                      history
                        ? "商品 / 单号"
                        : kind === "操作审计"
                          ? "操作 / 账号"
                          : inventory
                            ? "商品 / 编码"
                            : "名称 / " + caption("code")
                    }}
                  </th>
                  <th
                    v-for="k in fields"
                    :key="k"
                    :class="{ number: numeric.includes(k) }"
                  >
                    {{ caption(k) }}
                  </th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="r in rows" :key="r.id">
                  <td>
                    <button class="name link" @click="detail = r">
                      {{ r.name }}</button
                    ><small class="code-line">{{ r.code }}</small>
                  </td>
                  <td
                    v-for="k in fields"
                    :key="k"
                    :class="{
                      number: numeric.includes(k),
                      shortage: k === 'gap' && r.gap > 0,
                    }"
                  >
                    <StatusText v-if="k === 'state'" :text="r.state" /><template
                      v-else
                      >{{ display(r, k) }}</template
                    >
                  </td>
                  <td>
                    <div class="row-actions">
                      <button class="link" @click="detail = r">详情</button
                      ><button
                        v-for="a in commands(r).slice(0, 1)"
                        :key="a"
                        class="link"
                        @click="run(a, r)"
                      >
                        {{ a }}
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="mobile-record-list">
            <article v-for="r in rows" :key="r.id">
              <div class="mobile-record-heading">
                <button class="name link" @click="detail = r">
                  {{ r.name }}</button
                ><StatusText v-if="r.state" :text="r.state" />
              </div>
              <p>{{ r.code }}</p>
              <p class="summary">
                <span
                  v-for="k in fields.filter(
                    (k) => !['state', 'author', 'handler'].includes(k),
                  )"
                  :key="k"
                  >{{ numeric.includes(k) ? caption(k) + " " : ""
                  }}{{ display(r, k) }}</span
                >
              </p>
              <div class="row-actions">
                <button class="link" @click="detail = r">详情</button
                ><button
                  v-for="a in commands(r)"
                  :key="a"
                  class="link"
                  @click="run(a, r)"
                >
                  {{ a }}
                </button>
              </div>
            </article>
          </div>
          <div class="pager">
            共 {{ total }} 条<button
              :disabled="page <= 1"
              @click="load(page - 1)"
            >
              上一页</button
            >{{ page }} / {{ Math.ceil(total / 8)
            }}<button :disabled="page * 8 >= total" @click="load(page + 1)">
              下一页
            </button>
          </div>
        </template>
      </section>
      <footer class="app-footer">
        上海如静知华信息科技有限公司 ·
        <a href="https://www.zhuatech.cn/">知华科技</a>
      </footer>
    </main>
    <RecordDrawer v-if="detail" :title="detail.name" @close="detail = null">
      <div class="detail-context">
        {{ sections[kind] }} / 详情
        <StatusText v-if="detail.state" :text="detail.state" />
      </div>
      <div class="detail-meta">{{ detail.code }}　{{ detail.action }}</div>
      <div class="action-bar">
        <button
          v-for="(a, i) in commands(detail)"
          :key="a"
          :class="{ primary: !i }"
          @click="run(a, detail)"
        >
          {{ a }}
        </button>
        <button
          v-if="kind === '单据' && detail.state === '已过账'"
          @click="go('流水', detail.code)"
        >
          查流水
        </button>
      </div>
      <div class="details-grid">
        <template v-for="k in project(detail)" :key="k"
          ><div class="muted">{{ caption(k) }}</div>
          <div>{{ display(detail, k) }}</div></template
        >
      </div>
    </RecordDrawer>
    <dialog
      ref="editor"
      class="editor"
      aria-labelledby="editor-title"
      @cancel.prevent="!busy && close()"
    >
      <form @submit.prevent="save">
        <h2 id="editor-title">
          {{ title
          }}<button
            type="button"
            class="link close"
            aria-label="关闭表单"
            :disabled="busy"
            @click="close"
          >
            <i class="next-icon next-icon-close next-medium"></i>
          </button>
        </h2>
        <div class="editor-body">
          <p v-if="origin" class="context">
            {{ origin.name }} · {{ origin.code }} {{ origin.action }}
            {{ origin.wh ? display(origin, "route") : "" }}
            {{ origin.qty != null ? display(origin, "amount") : "" }}
            <template v-if="isReturn && op === '制单'">
              · 可退 {{ origin.qty - origin.returned }}
              {{ origin.unit }}</template
            >
          </p>
          <p
            v-if="
              op === '制单' &&
              (!options.items.length ||
                !options.warehouses.length ||
                (action === '采购入库' && !options.suppliers.length))
            "
            role="alert"
          >
            请先由管理员补全商品、仓库和采购所需的供应商
          </p>
          <template v-for="k in inputs" :key="k">
            <fieldset v-if="k === 'scope'">
              <legend>授权仓库（必选）</legend>
              <label v-for="w in options.warehouses" :key="w.id"
                ><input v-model="scopes" type="checkbox" :value="w.id" />{{
                  w.name
                }}</label
              >
            </fieldset>
            <label v-else
              ><span>{{
                k === "qty"
                  ? action === "盘点"
                    ? "实盘数量"
                    : "数量"
                  : k === "code" && op === "制单"
                    ? "单号"
                    : k === "wid" && action === "仓间调拨"
                      ? "调出仓库"
                      : labels[k]
              }}</span>
              <select
                v-if="choices[k]"
                v-model="form[k]"
                required
                @change="k === 'wid' && (form.dest = '')"
              >
                <option disabled value="">请选择</option>
                <option v-for="o in choices[k]" :key="o.id" :value="o.id">
                  {{ o.code ? o.code + " · " : "" }}{{ o.name
                  }}{{ o.unit ? " / " + o.unit : "" }}
                </option>
              </select>
              <input
                v-else
                v-model="form[k]"
                :type="['password', 'old'].includes(k) ? 'password' : 'text'"
                :required="k !== 'note'"
                :maxlength="sizes[k] || 16"
                :placeholder="k === 'password' ? '至少 10 个字符' : ''"
                :inputmode="
                  ['qty', 'safety'].includes(k)
                    ? 'numeric'
                    : k === 'price'
                      ? 'decimal'
                      : 'text'
                "
              />
            </label>
          </template>
          <p v-if="stock" class="balance">
            {{ stock.wh }} · 当前可用 {{ stock.qty }} {{ stock.unit }}
            <template v-if="action === '盘点' && form.qty !== undefined">
              · 差异
              {{
                signed(Number(form.qty) - (origin?.counted ?? stock.qty))
              }}</template
            >
          </p>
          <p v-if="stockError" role="alert">
            {{ stockError }}
            <button type="button" @click="lookupStock">重试</button>
          </p>
          <p v-if="warning" class="context">{{ warning }}</p>
        </div>
        <div class="bar">
          <p v-if="error" role="alert">{{ error }}</p>
          <button
            class="primary"
            :disabled="busy || (op === '制单' && action === '盘点' && !stock)"
          >
            {{
              warning ? "确认" + op : op === "制单" ? "保存草稿" : "保存"
            }}</button
          ><button type="button" :disabled="busy" @click="close">取消</button>
        </div>
      </form>
    </dialog>
  </template>
</template>
