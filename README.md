[中文](README.md) | [English](README.en.md)

# StockDesk · 知华进销存管理系统

[知华科技（上海如静知华信息科技有限公司）](https://www.zhuatech.cn/) · v1.0.0 · Vue 3 · Spring Boot · MySQL 8.4

仓管员按仓查可用量，办理采购入库、销售出库、退货、调拨和盘点。管理人员通过单号追溯每一次库存变化。

**商业授权与定制开发** · 微信 zhuatech / zhuatech2 · [han@zhuatech.cn](mailto:han@zhuatech.cn)

[部署与操作手册](docs/operations.md) · [非商业许可](LICENSE)

## 业务单据

草稿不占用可用量。过账时重新检查库存和仓库权限，已过账单据不能重复办理。截图来自虚构样例。

![业务单据](docs/images/list-1440.png)

![调拨草稿](docs/images/detail-1440.png)

![编辑单据](docs/images/edit-1440.png)

<img src="docs/images/list-390.png" width="230" alt="手机列表"> <img src="docs/images/detail-390.png" width="230" alt="手机详情"> <img src="docs/images/edit-390.png" width="230" alt="手机编辑">

## 采购、销售与退货

单据按商品分开。退货从原单发起，沿用仓库与单价，可分次退货。示例售出 24 包，已退 3 包，再退 22 包会被拒绝。

![采购入库](docs/images/new.png)

![销售出库](docs/images/sale.png)

![退货上限](docs/images/limit.png)

<img src="docs/images/new-390.png" width="230" alt="手机制单"> <img src="docs/images/confirm.png" width="230" alt="确认过账">

## 调拨与盘点

同一张调拨单在两仓同时记账。盘点录入实盘数，账面变化后必须重盘。

![调拨详情](docs/images/transfer.png)

![双仓流水](docs/images/pair.png)

![盘点差异](docs/images/count.png)

## 库存与预警

按仓核对可用量、安全库存、缺口和流水。缺货和低库存单独列出。

![分仓库存](docs/images/inventory.png)

![库存预警](docs/images/alerts.png)

![库存流水](docs/images/ledger.png)

<img src="docs/images/inventory-360.png" width="230" alt="手机库存"> <img src="docs/images/alerts-360.png" width="230" alt="手机预警"> <img src="docs/images/ledger-360.png" width="230" alt="手机流水">

## 资料与权限

管理员维护商品、供应商、仓库和仓管员。查看或过账调拨单须具备两仓权限。

![商品档案](docs/images/items.png)

![编辑商品](docs/images/item-edit.png)

![供应商](docs/images/supplier.png)

![仓库资料](docs/images/warehouse.png)

![调整权限](docs/images/permissions.png)

![操作审计](docs/images/audit.png)

其他视口 · [login](docs/images/login.png) · [list-1366](docs/images/list-1366.png) · [list-360](docs/images/list-360.png) · [detail-360](docs/images/detail-360.png) · [edit-360](docs/images/edit-360.png)

## 安装启动

准备 Node.js 24.19+ 和 Docker Compose v2。在项目根目录执行以下命令。

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
```

访问 http://127.0.0.1:4351/，使用 admin 和 .env 中的 ADMIN_PASSWORD，首次登录后改密。依次新增仓库、供应商和商品，保存采购草稿后过账。生产库默认无样例。

单组织部署，整数数量，元计价、分存储。无预占、批次、财务结算或外部通知。库存业务独立实现，选题参考色卡会公开目录中的联网进销存简介。

### 仅限独立空库的回归测试

```sh
npm ci --ignore-scripts
npm run verify
npx playwright install chromium
WEB_PORT=18581 node scripts/init-env.js .env.qa
docker compose -p stockqa --env-file .env.qa up -d --build --wait --wait-timeout 240
STOCK_ENV=.env.qa CHANNEL=chromium npm test
docker compose -p stockqa --env-file .env.qa stop
```

## 授权与联系

仅限个人学习、技术研究和非商业交流。商用、企业部署、二次开发须事先取得书面授权。软件按现状提供。提交问题请提供已脱敏的复现步骤，安全问题请私下发至 [han@zhuatech.cn](mailto:han@zhuatech.cn)

[LICENSE](LICENSE) · [Wind](vendor/README.md) · [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)

| WeChat zhuatech | WeChat zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="WeChat zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="WeChat zhuatech2"> |
