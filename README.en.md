[中文](README.md) | [English](README.en.md)

# StockDesk · Warehouse inventory management

[ZhiHua Technology (Shanghai Rujing Zhihua Information Technology Co., Ltd.)](https://www.zhuatech.cn/) · v1.0.0 · Vue 3 · Spring Boot · MySQL 8.4

Receive purchases, ship sales, return goods, transfer stock and count physical units. Trace movements by document number. The interface and operator guide are in Chinese.

For licensing and customization contact [han@zhuatech.cn](mailto:han@zhuatech.cn) or [jack@zhuatech.cn](mailto:jack@zhuatech.cn). WhatsApp [+86 17521234993](https://wa.me/8617521234993). WeChat zhuatech / zhuatech2.

[Operator guide](docs/operations.md) · [Non-commercial license](LICENSE)

## Stock documents

Drafts reserve no stock. Posting checks available units and warehouse access again. Each document can be posted once. The screenshots show sample data.

![list 1440](docs/images/list-1440.png)

![detail 1440](docs/images/detail-1440.png)

![edit 1440](docs/images/edit-1440.png)

<img src="docs/images/list-390.png" width="230" alt="list 390"> <img src="docs/images/detail-390.png" width="230" alt="detail 390"> <img src="docs/images/edit-390.png" width="230" alt="edit 390">

## Receipts, sales and returns

Each document covers one SKU. Returns use the original warehouse and unit price. Here 24 packs were shipped and 3 returned. A further return of 22 exceeds the remaining 21.

![new](docs/images/new.png)

![sale](docs/images/sale.png)

![limit](docs/images/limit.png)

<img src="docs/images/new-390.png" width="230" alt="new 390"> <img src="docs/images/confirm.png" width="230" alt="confirm">

## Transfers and counts

A transfer posts both legs in one transaction. Enter the physical count. If the balance changes before posting, count again.

![transfer](docs/images/transfer.png)

![pair](docs/images/pair.png)

![count](docs/images/count.png)

## Availability and alerts

Compare available units and safety levels per warehouse. Inspect shortages and trace each change to its document.

![inventory](docs/images/inventory.png)

![alerts](docs/images/alerts.png)

![ledger](docs/images/ledger.png)

<img src="docs/images/inventory-360.png" width="230" alt="inventory 360"> <img src="docs/images/alerts-360.png" width="230" alt="alerts 360"> <img src="docs/images/ledger-360.png" width="230" alt="ledger 360">

## Catalog and access

Administrators manage products, suppliers, sites and staff. Both warehouses must be assigned to view or post a transfer.

![items](docs/images/items.png)

![item edit](docs/images/item-edit.png)

![supplier](docs/images/supplier.png)

![warehouse](docs/images/warehouse.png)

![permissions](docs/images/permissions.png)

![audit](docs/images/audit.png)

Additional views · [login](docs/images/login.png) · [list-1366](docs/images/list-1366.png) · [list-360](docs/images/list-360.png) · [detail-360](docs/images/detail-360.png) · [edit-360](docs/images/edit-360.png)

## Installation

Use Node.js 24.19+ and Docker Compose v2. Run at the repository root.

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
```

Open http://127.0.0.1:4351/ with admin and ADMIN_PASSWORD from .env. Change the password. Add a warehouse, supplier and item before creating and posting the first purchase receipt. Production starts without sample records.

Single organization, integer units and CNY prices stored in cents. No reservations, batch tracking, accounting settlement or external notifications. The public Sekahui inventory listing inspired the topic. The implementation is independent.

### Regression tests on a disposable empty database only

```sh
npm ci --ignore-scripts
npm run verify
npx playwright install chromium
WEB_PORT=18581 node scripts/init-env.js .env.qa
docker compose -p stockqa --env-file .env.qa up -d --build --wait --wait-timeout 240
STOCK_ENV=.env.qa CHANNEL=chromium npm test
docker compose -p stockqa --env-file .env.qa stop
```

## License and contact

Personal study, technical research and non-commercial exchange only. Commercial use, enterprise deployment and derivative development require prior written authorization. Provided as is. Include sanitized steps in issues. Report security concerns privately to [han@zhuatech.cn](mailto:han@zhuatech.cn)

[LICENSE](LICENSE) · [Wind](vendor/README.md) · [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)

| WeChat zhuatech | WeChat zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="WeChat zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="WeChat zhuatech2"> |
