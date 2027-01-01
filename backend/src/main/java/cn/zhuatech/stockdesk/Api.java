package cn.zhuatech.stockdesk;

import static cn.zhuatech.stockdesk.Rules.*;

import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Api {
  final Book book;
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final String dummy;

  Api(Book book, JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.book = book;
    this.db = db;
    this.encoder = encoder;
    dummy = encoder.encode(UUID.randomUUID().toString());
  }

  User current(HttpServletRequest r) {
    var session = r.getSession(false);
    User u = book.active(session == null ? null : (User) session.getAttribute("user"), false);
    String expected = r.getHeader("X-Account");
    if (expected != null && !expected.equals(u.login())) throw new Problem(401, "登录账号已切换");
    return u;
  }

  void header(String h) {
    if (!"1".equals(h)) throw new Problem(403, "无效请求");
  }

  @PostMapping("/login")
  Object login(
      HttpServletRequest r,
      @RequestHeader(value = "X-StockDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    String login = field(data, "login", 32), pass = field(data, "password", 72);
    if (data.get("password").getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new Problem("密码长度超限");
    var users =
        db.queryForList(
            "select id,login,label,passhash,kind,revision from account where login=? and enabled=1",
            login);
    boolean valid =
        encoder.matches(
            data.get("password"),
            users.isEmpty() ? dummy : users.getFirst().get("passhash").toString());
    if (!valid || users.isEmpty() || pass.isEmpty()) {
      book.audit("访客", "登录", "账号或密码错误", "失败");
      throw new Problem(401, "账号或密码错误");
    }
    var a = users.getFirst();
    var u =
        new User(
            (int) a.get("id"),
            (String) a.get("login"),
            (String) a.get("label"),
            (String) a.get("kind"),
            (int) a.get("revision"));
    if (r.getSession(false) != null) r.getSession().invalidate();
    r.getSession(true).setAttribute("user", u);
    book.audit(u.login(), "登录", u.kind(), "成功");
    return u;
  }

  @PostMapping("/logout")
  Object logout(
      HttpServletRequest r, @RequestHeader(value = "X-StockDesk", defaultValue = "") String h) {
    header(h);
    if (r.getSession(false) != null) r.getSession().invalidate();
    return Map.of("ok", true);
  }

  @GetMapping("/session")
  Object session(HttpServletRequest r) {
    var u = current(r);
    return Map.of("user", u);
  }

  @PostMapping("/command")
  Object command(
      HttpServletRequest r,
      @RequestHeader(value = "X-StockDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    var u = current(r);
    try {
      Object answer = book.command(u, data);
      if ("改密".equals(data.get("op"))) r.getSession().invalidate();
      return answer;
    } catch (Problem | DataAccessException e) {
      String op = Objects.toString(data.get("op"), "");
      book.audit(
          u.login(),
          Book.OPS.contains(op) ? op : "请求",
          Objects.toString(data.get("id"), "").matches("[0-9]{1,9}") ? "ID " + data.get("id") : "—",
          e instanceof Problem p && p.status == 403 ? "拒绝" : "失败");
      throw e;
    }
  }

  @ExceptionHandler(Problem.class)
  ResponseEntity<?> problem(Problem p) {
    return ResponseEntity.status(p.status).body(Map.of("message", p.getMessage()));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  ResponseEntity<?> duplicate() {
    return ResponseEntity.status(409).body(Map.of("message", "编码、账号或单号已存在，请核对记录"));
  }

  @ExceptionHandler(DataAccessException.class)
  ResponseEntity<?> unavailable() {
    return ResponseEntity.status(503).body(Map.of("message", "数据库繁忙，请刷新核对后重试"));
  }

  String allowed(User u, String field) {
    return u.admin()
        ? "1=1"
        : field + " in (select wid from access_scope where uid=" + u.id() + ")";
  }

  @GetMapping("/options")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object options(HttpServletRequest r) {
    User u = current(r);
    return Map.of(
        "warehouses",
        db.queryForList(
            "select id,name,code from warehouse where " + allowed(u, "id") + " order by code"),
        "items",
        db.queryForList("select id,name,unit,code from item order by code"),
        "suppliers",
        db.queryForList("select id,name,code from supplier order by code"));
  }

  @GetMapping("/page")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object page(
      HttpServletRequest r,
      @RequestParam String kind,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String state,
      @RequestParam(defaultValue = "") String action,
      @RequestParam(defaultValue = "0") int wid,
      @RequestParam(defaultValue = "0") int sku,
      @RequestParam(defaultValue = "") String day) {
    User u = current(r);
    if (page < 1 || page > 1000000 || q.length() > 100 || wid < 0 || sku < 0)
      throw new Problem("查询条件错误");
    if (wid > 0) book.warehouse(u, wid);
    String sql =
        switch (kind) {
          case "商品" -> "select * from item";
          case "供应商" -> "select * from supplier";
          case "仓库" -> "select * from warehouse where " + allowed(u, "id");
          case "仓管员" -> {
            u.require(u.admin());
            yield "select a.id,a.login code,a.label name,a.revision,a.created,if(a.enabled=1,'启用','停用') state, group_concat(w.name order by w.id separator '、') scopeNames, group_concat(w.id order by w.id) scope from account a join access_scope x on x.uid=a.id join warehouse w on w.id=x.wid where a.kind='staff' group by a.id";
          }
          case "操作审计" -> {
            u.require(u.admin());
            yield "select id,action name,actor code,created,subject,state from audit";
          }
          case "库存", "预警" ->
              "select concat(w.id,'-',i.id) id,i.id sku,w.id wid,w.name wh,i.code,i.name,i.unit,i.safety,coalesce(b.qty,0) qty,coalesce(b.revision,0) revision,greatest(0,i.safety-coalesce(b.qty,0)) gap,case when coalesce(b.qty,0)=0 then '缺货' when b.qty<i.safety then '低库存' else '正常' end state from item i cross join warehouse w left join balance b on b.sku=i.id and b.wid=w.id where "
                  + allowed(u, "w.id");
          case "单据" ->
              "select t.*,w.name wh,v.name target,i.code itemCode,i.name,i.unit,s.code sourceCode from ticket t join warehouse w on w.id=t.wid left join warehouse v on v.id=t.dest join item i on i.id=t.sku left join ticket s on s.id=t.source where "
                  + allowed(u, "t.wid")
                  + " and (t.dest is null or "
                  + allowed(u, "t.dest")
                  + ")";
          case "流水" ->
              "select l.*,t.action,t.handled created,t.handler,t.code,i.name,i.code itemCode,i.unit,w.name wh from ledger l join ticket t on t.id=l.ticket join warehouse w on w.id=l.wid join item i on i.id=l.sku where "
                  + allowed(u, "l.wid");
          default -> throw new Problem("未知查询");
        };
    var args = new ArrayList<Object>();
    String from = " from (" + sql + ") p where 1=1";
    boolean docs = kind.equals("单据"),
        journal = kind.equals("流水"),
        stock = Set.of("库存", "预警").contains(kind);
    if (!q.isBlank()) {
      from +=
          " and locate(?,concat_ws(' ',code,name"
              + (docs
                  ? ",partner,itemCode,sourceCode,note"
                  : journal ? ",itemCode" : kind.equals("操作审计") ? ",subject" : "")
              + "))>0";
      args.add(q.strip());
    }
    if (kind.equals("预警")) from += " and state<>'正常'";
    if (!state.isBlank() && (docs || stock || Set.of("操作审计", "仓管员").contains(kind))) {
      from += " and state=?";
      args.add(state);
    }
    if (!action.isBlank() && (docs || journal)) {
      from += " and action=?";
      args.add(action);
    }
    if ((docs || journal || stock) && wid > 0) {
      from += docs ? " and ? in (wid,dest)" : " and wid=?";
      args.add(wid);
    }
    if ((docs || journal || stock) && sku > 0) {
      from += " and sku=?";
      args.add(sku);
    }
    if (!day.isBlank() && (docs || journal || kind.equals("操作审计"))) {
      try {
        args.add(LocalDate.parse(day));
      } catch (Exception e) {
        throw new Problem("请检查日期");
      }
      from += " and date(created)=?";
    }
    int count = db.queryForObject("select count(*)" + from, Integer.class, args.toArray());
    String order = stock ? "gap desc,sku desc,wid" : "id desc";
    var rows =
        db.queryForList(
            "select *" + from + " order by " + order + " limit 8 offset " + ((page - 1) * 8),
            args.toArray());
    // DATETIME stores the Shanghai wall clock. Emit an explicit offset for all clients.
    for (var row : rows)
      row.replaceAll(
          (k, v) ->
              v instanceof java.sql.Timestamp t
                  ? t.toLocalDateTime()
                      .atOffset(ZoneOffset.ofHours(8))
                      .format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                  : v);
    return Map.of("total", count, "rows", rows);
  }
}
