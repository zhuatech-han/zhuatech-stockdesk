package cn.zhuatech.stockdesk;

import static cn.zhuatech.stockdesk.Rules.*;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Book {
  static final Set<String> OPS =
      Set.of("商品", "供应商", "仓库", "仓管员", "权限", "停用", "启用", "重置密码", "改密", "制单", "编辑", "过账", "作废");
  static final Set<String> TYPES = Set.of("采购入库", "销售出库", "采购退货", "销售退货", "仓间调拨", "盘点");
  private final JdbcTemplate db;
  private final BCryptPasswordEncoder encoder;

  Book(JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.db = db;
    this.encoder = encoder;
  }

  void audit(String actor, String action, String subject, String state) {
    db.update(
        "insert into audit(actor,action,subject,state,created) values(?,?,?,?,?)",
        actor,
        action,
        subject,
        state,
        now());
  }

  User active(User u, boolean lock) {
    if (u == null
        || db.queryForList(
                "select id from account where id=? and enabled=1 and revision=?"
                    + (lock ? " for share" : ""),
                u.id(),
                u.revision())
            .isEmpty()) throw new Problem(401, "请重新登录");
    return u;
  }

  Map<String, Object> row(String sql, Object... args) {
    var list = db.queryForList(sql, args);
    if (list.isEmpty()) throw new Problem(404, "记录不存在");
    return list.getFirst();
  }

  int last() {
    return db.queryForObject("select last_insert_id()", Integer.class);
  }

  void warehouse(User u, int wid) {
    if (!u.admin())
      u.require(
          !db.queryForList("select uid from access_scope where uid=? and wid=?", u.id(), wid)
              .isEmpty());
    row("select id from warehouse where id=?", wid);
  }

  static String code(Map<String, String> d) {
    var value = field(d, "code", 32);
    if (!value.matches("[a-zA-Z0-9][a-zA-Z0-9_-]*"))
      throw new Problem("编码仅支持字母、数字、短横线和下划线，以字母或数字开头");
    return value.toUpperCase(Locale.ROOT);
  }

  static int quantity(String s, boolean zero) {
    if (s == null || !s.matches("0|[1-9][0-9]{0,8}") || !zero && s.equals("0"))
      throw new Problem(zero ? "请输入 0 至 999999999 的整数" : "请输入 1 至 999999999 的整数");
    return Integer.parseInt(s);
  }

  static void changed(int count) {
    if (count != 1) throw new Problem(409, "记录已变更，请刷新后核对");
  }

  @Transactional
  public Object command(User u, Map<String, String> d) {
    String op = field(d, "op", 12);
    if (!OPS.contains(op)) throw new Problem("不支持该操作");
    if (!Set.of("改密", "编辑", "制单", "过账", "作废").contains(op)) u.require(u.admin());
    if (op.equals("改密")) row("select id from account where id=? for update", u.id());
    active(u, true);
    int key = d.containsKey("id") ? id(d, "id") : 0;
    String subject = "";
    switch (op) {
      case "商品", "供应商", "仓库" -> {
        String name = field(d, "name", op.equals("商品") ? 80 : 60);
        boolean add = key == 0;
        int rev = add ? 0 : id(d, "revision");
        int result =
            switch (op) {
              case "商品" ->
                  add
                      ? db.update(
                          "insert into item(code,name,unit,safety) values(?,?,?,?)",
                          code(d),
                          name,
                          field(d, "unit", 8),
                          quantity(d.get("safety"), true))
                      : db.update(
                          "update item set name=?,safety=?,revision=revision+1 where id=? and revision=?",
                          name,
                          quantity(d.get("safety"), true),
                          key,
                          rev);
              case "供应商" ->
                  add
                      ? db.update(
                          "insert into supplier(code,name,contact) values(?,?,?)",
                          code(d),
                          name,
                          field(d, "contact", 80))
                      : db.update(
                          "update supplier set name=?,contact=?,revision=revision+1 where id=? and revision=?",
                          name,
                          field(d, "contact", 80),
                          key,
                          rev);
              default ->
                  add
                      ? db.update(
                          "insert into warehouse(code,name,address) values(?,?,?)",
                          code(d),
                          name,
                          field(d, "address", 120))
                      : db.update(
                          "update warehouse set name=?,address=?,revision=revision+1 where id=? and revision=?",
                          name,
                          field(d, "address", 120),
                          key,
                          rev);
            };
        changed(result);
        if (add) key = last();
        subject = (add ? "新增 " : "修改 ") + name;
      }
      case "仓管员", "权限" -> {
        if (op.equals("仓管员")) {
          var login = field(d, "login", 32);
          if (!login.matches("[A-Za-z0-9_-]{3,32}")) throw new Problem("账号限 3–32 位字母、数字、短横线和下划线");
          db.update(
              "insert into account(login,label,passhash,kind,created) values(?,?,?,'staff',?)",
              login,
              field(d, "label", 40),
              encoder.encode(password(d.get("password"))),
              now());
          key = last();
        } else {
          changed(
              db.update(
                  "update account set revision=revision+1 where id=? and kind='staff' and revision=?",
                  key,
                  id(d, "revision")));
          db.update("delete from access_scope where uid=?", key);
        }
        String scope = field(d, "scope", 500);
        for (String w : scope.split(",", -1)) {
          int wid = quantity(w, false);
          warehouse(u, wid);
          db.update("insert into access_scope values(?,?)", key, wid);
        }
        subject = "授权仓库 " + scope.substring(0, Math.min(115, scope.length()));
      }
      case "停用", "启用" ->
          changed(
              db.update(
                  "update account set enabled=?,revision=revision+1 where kind='staff' and id=? and revision=?",
                  op.equals("启用") ? 1 : 0,
                  key,
                  id(d, "revision")));
      case "重置密码", "改密" -> {
        if (op.equals("改密")) {
          key = u.id();
          if (!encoder.matches(
              Objects.toString(d.get("old"), ""),
              row("select passhash from account where id=?", key).get("passhash").toString()))
            throw new Problem("原密码错误");
        } else
          u.require(
              !row("select kind from account where id=? for update", key)
                  .get("kind")
                  .equals("admin"));
        changed(
            db.update(
                "update account set passhash=?,revision=revision+1 where id=?",
                encoder.encode(password(d.get("password"))),
                key));
      }
      case "制单" -> {
        key = create(u, d);
        subject = code(d);
      }
      default -> {
        var t = row("select * from ticket where id=? for update", id(d, "id"));
        int wid = (int) t.get("wid"), sku = (int) t.get("sku");
        Integer dest = (Integer) t.get("dest");
        warehouse(u, wid);
        if (dest != null) warehouse(u, dest);
        if (!"草稿".equals(t.get("state")) || id(d, "revision") != (int) t.get("revision"))
          throw new Problem(409, "仅能办理当前版本的草稿，请刷新核对");
        String action = (String) t.get("action");
        subject = t.get("code").toString();
        if (op.equals("编辑")) {
          int qty = quantity(d.get("qty"), action.equals("盘点"));
          if (t.get("source") != null)
            checkReturn(row("select * from ticket where id=?", t.get("source")), qty);
          db.update(
              "update ticket set qty=?,note=?,revision=revision+1 where id=?", qty, note(d), key);
        } else {
          if (op.equals("过账")) post(t, key, action, wid, dest, sku);
          db.update(
              "update ticket set state=?,handler=?,handled=?,revision=revision+1 where id=?",
              op.equals("过账") ? "已过账" : "已作废",
              u.login(),
              now(),
              key);
        }
      }
    }
    audit(u.login(), op, "#" + key + " " + subject, "成功");
    return Map.of("id", key);
  }

  static String note(Map<String, String> d) {
    return Objects.toString(d.get("note"), "").isBlank() ? "" : field(d, "note", 120);
  }

  static void checkReturn(Map<String, Object> t, int qty) {
    if (qty > (int) t.get("qty") - (int) t.get("returned")) throw new Problem(409, "超过原单可退数量");
  }

  int create(User u, Map<String, String> d) {
    String action = field(d, "action", 12);
    if (!TYPES.contains(action)) throw new Problem("单据类型错误");
    int wid = id(d, "wid"), sku = id(d, "sku"), qty = quantity(d.get("qty"), action.equals("盘点"));
    warehouse(u, wid);
    row("select id from item where id=?", sku);
    Integer dest = null, supplier = null, source = null;
    String partner = "";
    long price = 0;
    int counted = 0, rev = 0;
    switch (action) {
      case "采购入库" -> {
        supplier = id(d, "supplier");
        partner = row("select name from supplier where id=?", supplier).get("name").toString();
        price = money(d.get("price"));
      }
      case "销售出库" -> {
        partner = field(d, "partner", 80);
        price = money(d.get("price"));
      }
      case "采购退货", "销售退货" -> {
        source = id(d, "source");
        var t = row("select * from ticket where id=?", source);
        warehouse(u, (int) t.get("wid"));
        if (!"已过账".equals(t.get("state"))
            || !(action.equals("销售退货") ? "销售出库" : "采购入库").equals(t.get("action"))
            || wid != (int) t.get("wid")
            || sku != (int) t.get("sku")) throw new Problem("退货需关联同仓同商品的已过账原单");
        checkReturn(t, qty);
        supplier = (Integer) t.get("supplier");
        partner = (String) t.get("partner");
        price = (long) t.get("price");
      }
      case "仓间调拨" -> {
        dest = id(d, "dest");
        if (dest == wid) throw new Problem("调出与调入仓库必须不同");
        warehouse(u, dest);
      }
      case "盘点" -> {
        var b = lock(wid, sku);
        rev = (int) b.get("revision");
        counted = (int) b.get("qty");
        if (rev != quantity(d.get("base_rev"), true)) throw new Problem(409, "账面数量已变化，请重新盘点");
      }
    }
    db.update(
        "insert into ticket(code,action,wid,dest,sku,supplier,partner,qty,price,source,counted,base_rev,note,author,created) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        code(d),
        action,
        wid,
        dest,
        sku,
        supplier,
        partner,
        qty,
        price,
        source,
        counted,
        rev,
        note(d),
        u.login(),
        now());
    return last();
  }

  // Ensure a unique balance row even on the first receipt. Lock both sides in warehouse order.
  Map<String, Object> lock(int wid, int sku) {
    db.update("insert into balance(wid,sku) values(?,?) on duplicate key update qty=qty", wid, sku);
    return row("select qty,revision from balance where wid=? and sku=? for update", wid, sku);
  }

  void post(Map<String, Object> t, int key, String action, int wid, Integer dest, int sku) {
    int qty = (int) t.get("qty");
    if (t.get("source") != null) {
      var original = row("select * from ticket where id=? for update", t.get("source"));
      checkReturn(original, qty);
      db.update("update ticket set returned=returned+? where id=?", qty, t.get("source"));
    }
    if (dest != null && dest < wid) lock(dest, sku);
    var b = lock(wid, sku);
    if (dest != null && dest > wid) lock(dest, sku);
    if (action.equals("盘点") && !b.get("revision").equals(t.get("base_rev")))
      throw new Problem(409, "盘点后已有新流水，请作废后重新盘点");
    int delta =
        switch (action) {
          case "盘点" -> qty - (int) t.get("counted");
          case "采购入库", "销售退货" -> qty;
          default -> -qty;
        };
    move(key, wid, sku, delta);
    if (dest != null) move(key, dest, sku, qty);
  }

  void move(int key, int wid, int sku, int delta) {
    int before =
        db.queryForObject("select qty from balance where wid=? and sku=?", Integer.class, wid, sku);
    long after = check((long) before + delta, "可用库存");
    changed(
        db.update(
            "update balance set qty=?,revision=revision+1 where wid=? and sku=?", after, wid, sku));
    db.update(
        "insert into ledger(ticket,wid,sku,prior_qty,delta,after_qty) values(?,?,?,?,?,?)",
        key,
        wid,
        sku,
        before,
        delta,
        after);
  }
}
