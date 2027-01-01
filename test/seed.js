import {client,checks} from './client.js'
import assert from 'node:assert/strict'
import {setTimeout as wait} from 'node:timers/promises'
const {cmd,list,login}=client()
await login()
assert.equal((await list('商品')).total,0,'Requires a fresh test database')
for(const [code,name,address] of [['WH01','浦东中心仓','一楼 A 区'],['WH02','虹桥周转仓','二楼 B 区']])await cmd('仓库',{code,name,address})
await cmd('供应商',{code:'SUP01',name:'青禾包装（示例）',contact:'业务一组'})
const names=['环保纸箱 · 中号','牛皮纸信封','防震气泡膜','瓦楞护角','透明封箱带','打包扣','可降解快递袋','蜂窝缓冲纸','热敏标签 · 80 mm','再生纸填充条','棉质捆扎绳','双层防潮纸箱']
let serial=0
async function add(action,sku,qty,extra={},draft=false){
 const {id}=await cmd('制单',{code:'SD-2701-'+String(++serial).padStart(4,'0'),action,sku,wid:1,qty,price:'12.80',supplier:1,...extra})
 if(!draft)await cmd('过账',{id,revision:1})
 return id
}
for(const [i,name] of names.entries()){
 const {id}=await cmd('商品',{code:'PK-'+(2101+i),name,unit:['箱','包','卷','箱','卷','袋','包','卷','卷','袋','卷','箱'][i],safety:20+i})
 await add('采购入库',id,i%3===0?16:135+i)
 await wait(250)
}
const source=await add('销售出库',2,24,{partner:'长宁门店'})
await add('销售退货',2,3,{source,note:'外包装完好'})
await add('仓间调拨',3,48,{dest:2})
await add('盘点',4,15,{base_rev:1,note:'货架 A-04 复核'})
await add('采购退货',1,2,{source:1})
await add('销售出库',7,5,{partner:'静安门店'},true)
await add('仓间调拨',11,42,{dest:2},true)
console.log('seed',checks,'HTTP responses')
