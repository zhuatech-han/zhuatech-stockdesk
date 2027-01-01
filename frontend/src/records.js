export const sections = {
  单据: "业务单据",
  库存: "分仓库存",
  预警: "库存预警",
  流水: "库存流水",
  商品: "商品档案",
  供应商: "供应商",
  仓库: "仓库资料",
  仓管员: "仓管员",
  操作审计: "操作审计",
};
export const kinds = [
  "采购入库",
  "销售出库",
  "采购退货",
  "销售退货",
  "仓间调拨",
  "盘点",
];
export const states = {
  单据: ["草稿", "已过账", "已作废"],
  库存: ["正常", "低库存", "缺货"],
  预警: ["低库存", "缺货"],
  仓管员: ["启用", "停用"],
  操作审计: ["成功", "失败", "拒绝"],
};
export const cols = {
  单据: ["action", "route", "amount", "state", "created", "author"],
  库存: ["wh", "qty", "safety", "gap", "state"],
  预警: ["wh", "qty", "safety", "gap", "state"],
  流水: [
    "action",
    "wh",
    "prior_qty",
    "delta",
    "after_qty",
    "created",
    "handler",
  ],
  商品: ["unit", "safety"],
  供应商: ["contact"],
  仓库: ["address"],
  仓管员: ["scopeNames", "state", "created"],
  操作审计: ["subject", "state", "created"],
};
export const labels = {
  name: "名称",
  code: "编码",
  itemCode: "商品编码",
  action: "业务类型",
  route: "仓库",
  amount: "单据数量",
  qty: "可用量",
  safety: "安全库存",
  gap: "缺口",
  prior_qty: "变动前",
  delta: "变动",
  after_qty: "变动后",
  unit: "单位",
  contact: "联系方式",
  address: "地址",
  scopeNames: "授权仓库",
  state: "状态",
  created: "时间",
  author: "制单人",
  wh: "仓库",
  handler: "经办人",
  partner: "往来单位",
  price: "单价（元）",
  total: "金额（元）",
  sourceCode: "原单号",
  returned: "累计已退",
  counted: "盘点前",
  variance: "盘点差异",
  note: "备注",
  handled: "办理时间",
  subject: "对象",
  login: "账号",
  label: "姓名",
  password: "新密码",
  old: "原密码",
  scope: "授权仓库",
  wid: "仓库",
  dest: "调入仓库",
  supplier: "供应商",
  sku: "商品",
};
export const numeric = [
  "amount",
  "qty",
  "safety",
  "gap",
  "prior_qty",
  "delta",
  "after_qty",
];
export const signed = (n) => (n > 0 ? "+" + n : String(n));
export function display(r, k) {
  if (k === "route") return [r.wh, r.target].filter(Boolean).join(" → ");
  if (k === "amount") return r.qty + " " + r.unit;
  if (k === "variance") return signed(r.qty - r.counted);
  if (k === "delta") return signed(r.delta);
  if (k === "price" || k === "total") {
    const n = BigInt(r.price) * BigInt(k === "price" ? 1 : r.qty);
    return String(n / 100n) + "." + String(n % 100n).padStart(2, "0");
  }
  if (["created", "handled"].includes(k))
    return r[k]?.slice(0, 19).replace("T", " ") || "—";
  return r[k] ?? "—";
}
export function project(r) {
  const fields = [
    "name",
    "code",
    "itemCode",
    "action",
    "wh",
    "target",
    "qty",
    "unit",
    "partner",
    "price",
    "total",
    "sourceCode",
    "returned",
    "counted",
    "variance",
    "safety",
    "gap",
    "prior_qty",
    "delta",
    "after_qty",
    "author",
    "created",
    "handler",
    "handled",
    "contact",
    "scopeNames",
    "address",
    "subject",
    "note",
  ];
  return fields.filter((k) => {
    if (["variance", "counted"].includes(k)) return r.action === "盘点";
    if (["price", "total"].includes(k)) return !!r.price;
    if (k === "returned")
      return (
        ["采购入库", "销售出库"].includes(r.action) && r.state === "已过账"
      );
    return r[k] != null && r[k] !== "";
  });
}
