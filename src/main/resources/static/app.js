"use strict";
const $ = s => document.querySelector(s);
const money = n => new Intl.NumberFormat("en-IN", {style:"currency",currency:"INR"}).format(Number(n)||0);
const discounted = p => Number(p.price) * (1 - Number(p.discount || 0)/100);
const pages = ["dashboard","products","inventory","customers","orders","reports"];
let active = "dashboard";
let generation = 0;
let orderStatus = "";
let orderSearch = "";
let orderPageIndex = 0;
let reportFrom = "";
let reportTo = "";
const ns = "http://www.w3.org/2000/svg";
function icon(name) {
  const svg = document.createElementNS(ns,"svg"), use = document.createElementNS(ns,"use");
  svg.setAttribute("class","icon"); svg.setAttribute("aria-hidden","true");
  use.setAttribute("href","#i-"+name); svg.append(use); return svg;
}
function connection(online) {
  $("#connection-dot").className="connection-dot "+(online?"online":"offline");
  $("#connection-text").textContent=online?"Connected to server":"Server unavailable";
}
$("#today").textContent=new Intl.DateTimeFormat("en-IN",{weekday:"short",day:"numeric",month:"short",year:"numeric"}).format(new Date());

function el(tag, text, cls) {
  const node = document.createElement(tag);
  if (text !== undefined) node.textContent = text;
  if (cls) node.className = cls;
  return node;
}
function button(text, action, cls="secondary") {
  const b = el("button", text, cls);
  b.type = "button";
  b.addEventListener("click", action);
  return b;
}
function notify(message, error=false) {
  const n = $("#notice");
  n.textContent = message;
  n.className = error ? "error" : "";
  n.hidden = !message;
}
async function api(path, method="GET", data) {
  if (location.protocol === "file:") throw new Error("Open the app through Spring Boot at http://localhost:8080.");
  let response;
  try {
    response = await fetch(path, {method, headers: data === undefined ? {Accept:"application/json"} :
      {Accept:"application/json","Content-Type":"application/json"}, body:data === undefined ? undefined : JSON.stringify(data)});
  } catch { connection(false); throw new Error("Cannot reach Spring Boot. Check the Eclipse console."); }
  connection(true);
  const text = await response.text();
  let body;
  try { body = text ? JSON.parse(text) : null; } catch { body = text; }
  if (!response.ok) throw new Error(body?.detail || body?.message || (typeof body === "string" ? body : "Request failed ("+response.status+")."));
  return body;
}
function heading(title, subtitle, action) {
  const h = el("div", undefined, "heading");
  const copy = el("div");
  copy.append(el("h1", title), el("p", subtitle, "muted"));
  h.append(copy);
  if (action) h.append(action);
  return h;
}
function panel(title) {
  const p = el("section", undefined, "panel");
  if (title) p.append(el("h2", title));
  return p;
}
function table(headers, rows) {
  const wrap = el("div", undefined, "table-wrap");
  const t = el("table"), head = el("thead"), hr = el("tr"), body = el("tbody");
  headers.forEach(h => hr.append(el("th", h)));
  head.append(hr); t.append(head, body); wrap.append(t);
  for (const row of rows) {
    const tr = el("tr");
    for (const value of row) {
      const td = el("td");
      if (value instanceof Node) td.append(value); else td.textContent = String(value ?? "—");
      tr.append(td);
    }
    body.append(tr);
  }
  if (!rows.length) return el("p", "No records yet.", "empty");
  return wrap;
}
function tag(text, cls="") { return el("span", text, "tag "+cls); }
function actions(...nodes) { const a=el("div",undefined,"actions"); a.append(...nodes); return a; }
function field(label, name, type="text", value="", options={}) {
  const l = el("label", label), i = el("input");
  i.name=name; i.type=type; i.value=value ?? "";
  Object.assign(i, options);
  l.append(i); return l;
}
function modal(title, fields, onSubmit, submitText="Save") {
  const dialog=$("#dialog"), form=$("#dialog-form");
  $("#dialog-title").textContent=title;
  form.replaceChildren(...fields);
  const error=el("p","","form-error"); error.setAttribute("role","alert");
  const submit=el("button",submitText,"primary"); submit.type="submit";
  form.append(error,submit);
  form.onsubmit=async event => {
    event.preventDefault(); submit.disabled=true; error.textContent="";
    try { await onSubmit(new FormData(form),form); dialog.close(); }
    catch (e) { error.textContent=e.message; }
    finally { submit.disabled=false; }
  };
  dialog.showModal();
}
$("#close-dialog").addEventListener("click", () => $("#dialog").close());
async function reload(message="") {
  notify(message);
  await navigate();
}
async function navigate() {
  const requested = location.hash.slice(1);
  active = pages.includes(requested) ? requested : "dashboard";
  const current = ++generation;
  $("#current-page").textContent=active[0].toUpperCase()+active.slice(1);
  document.querySelectorAll("[data-page]").forEach(a => {
    a.classList.toggle("active",a.dataset.page===active);
    if(a.dataset.page===active) a.setAttribute("aria-current","page"); else a.removeAttribute("aria-current");
  });
  const page=$("#page"); page.replaceChildren(el("p","Loading…","muted"));
  try {
    const view = await views[active]();
    if(current===generation) page.replaceChildren(...view);
  } catch(e) {
    if(current===generation) {
      page.replaceChildren(heading("Unable to load",e.message,button("Retry",navigate,"primary")));
    }
  }
}
function metrics(items) {
  const grid=el("div",undefined,"metrics");
  for (const [label,value,symbol="chart",tone="indigo",caption=""] of items) {
    const m=el("div",undefined,"metric");
    const top=el("div",undefined,"metric-top"), badge=el("span",undefined,"metric-icon "+tone);
    badge.append(icon(symbol)); top.append(el("span",label,"metric-label"),badge);
    m.append(top,el("strong",value));
    if(caption) m.append(el("span",caption,"subtext"));
    grid.append(m);
  }
  return grid;
}
function bars(entries) {
  const root=el("div");
  const max=Math.max(1,...entries.map(e=>Number(e[1])||0));
  for(const [label,value] of entries) {
    const row=el("div",undefined,"bar-row"), track=el("div",undefined,"bar"), fill=el("span");
    fill.style.width=(Number(value)/max*100)+"%"; track.append(fill);
    row.append(el("span",label),track,el("strong",value)); root.append(row);
  }
  return root;
}
async function dashboard() {
  const [d,orders,products]=await Promise.all([api("/manage/dashboard"),api("/manage/orders"),api("/products")]);
  const chart=panel();
  const chartHead=el("div",undefined,"panel-head"), chartCopy=el("div");
  chartCopy.append(el("h2","Order activity"),el("p","Monthly orders, excluding cancelled orders","subtext"));
  chartHead.append(chartCopy,el("span","Monthly","tag")); chart.append(chartHead);
  const months=d.months.slice(-6);
  const area=el("div",undefined,"chart-area"), labels=el("div",undefined,"chart-labels");
  const max=Math.max(1,...months.map(m=>m.orders));
  for(const month of months) {
    const column=el("div",undefined,"chart-column"), bar=el("div",undefined,"chart-bar");
    bar.append(el("span",String(month.orders),"chart-value"));
    bar.style.height=(month.orders/max*88)+"%";
    bar.title=month.month+": "+month.orders+" orders";
    column.append(bar);area.append(column);labels.append(el("span",month.month));
  }
  if(!months.length) {
    area.append(el("span","No dated orders yet","chart-empty"));
    labels.append(el("span","New orders will appear here"));
  }
  chart.append(area,labels);
  const status=panel();
  status.append(el("h2","Order status"),el("p","Distribution of all orders","subtext"));
  const colors={Ordered:"#6366f1",Shipped:"#f59e0b",Delivered:"#14b8a6",Cancelled:"#f87171"};
  const entries=Object.entries(d.statuses), total=entries.reduce((sum,[,n])=>sum+Number(n),0);
  let start=0; const stops=[];
  for(const [name,n] of entries) {
    const end=start+(total?Number(n)/total*100:0);
    if(end>start) stops.push((colors[name]||"#94a3b8")+" "+start+"% "+end+"%");
    start=end;
  }
  const donut=el("div",undefined,"donut");
  donut.style.background=stops.length?"conic-gradient("+stops.join(",")+")":"#e2e8f0";
  const center=el("div",undefined,"donut-center");
  center.append(el("strong",total),el("small","Total orders"));donut.append(center);status.append(donut);
  const legend=el("div",undefined,"legend");
  for(const [name,n] of entries) {
    const item=el("div",undefined,"legend-item"), dot=el("span",undefined,"legend-dot status-"+name);
    item.append(dot,el("span",name),el("b",n));legend.append(item);
  }
  status.append(legend);
  const recent=panel(), recentHead=el("div",undefined,"panel-head"), recentCopy=el("div");
  recentCopy.append(el("h2","Recent orders"),el("p","Latest orders in your system","subtext"));
  recentHead.append(recentCopy,button("View orders",()=>location.hash="orders"));recent.append(recentHead);
  recent.append(table(["Order","Customer","Status","Total"],orders.slice(0,5).map(o=>[
    "#"+o.orderId,o.customerName,tag(o.status,o.status),money(o.totalAmount)
  ])));
  const stock=panel(), stockHead=el("div",undefined,"panel-head"), stockCopy=el("div");
  stockCopy.append(el("h2","Low stock"),el("p","Products with 5 or fewer units","subtext"));
  stockHead.append(stockCopy,button("Inventory",()=>location.hash="inventory"));stock.append(stockHead);
  const low=products.filter(p=>p.stock<=5).sort((a,b)=>a.stock-b.stock).slice(0,5);
  if (low.length) {
    stock.append(table(["Product","Stock"],low.map(p=>[p.productName,tag(p.stock+" left","low")])));
  } else {
    stock.append(el("p","No low-stock products.","empty"));
  }
  const upper=el("div",undefined,"dashboard-grid"), lower=el("div",undefined,"dashboard-grid");
  upper.append(chart,status);lower.append(recent,stock);
  return [heading("Dashboard","Track orders, sales and inventory.",button("Create order",orderForm,"primary")),
    metrics([["Products",d.products,"box","indigo","In your catalogue"],
      ["Customers",d.customers,"users","teal","Customer records"],
      ["Orders",d.orders,"orders","blue","All order statuses"],
      ["Delivered sales",money(d.deliveredSales),"wallet","amber","Completed deliveries"]]),upper,lower];
}
function productForm(p) {
  modal(p?"Edit product":"Add product",[
    field("Product name","productName","text",p?.productName||"",{required:true,maxLength:255}),
    field("Price (₹)","price","number",p?.price ?? "",{required:true,min:"0.01",step:"0.01"}),
    field("Discount (%)","discount","number",p?.discount ?? 0,{required:true,min:"0",max:"100",step:"0.01"}),
    field("Stock","stock","number",p?.stock ?? 0,{required:true,min:"0",step:"1"})
  ],async data=>{
    await api("/manage/products"+(p?"/"+p.productId:""),p?"PUT":"POST",{
      productName:data.get("productName"),price:Number(data.get("price")),
      discount:Number(data.get("discount")),stock:Number(data.get("stock"))
    });
    await reload("Product saved.");
  });
}
async function productPage(inventory=false) {
  const products=await api("/products");
  const content=panel(inventory?"Stock levels":"Product list");
  const search=el("input");search.type="search";search.placeholder="Search products";search.className="filter";
  const results=el("div"); content.append(search,results);
  function render() {
    const q=search.value.toLowerCase().trim();
    const rows=products.filter(p=>p.productName.toLowerCase().includes(q)).map(p=>{
      const edit=button(inventory?"Update stock":"Edit",()=>productForm(p));
      if(inventory) return [p.productId,p.productName,p.stock,tag(p.stock<=5?"Low stock":"In stock",p.stock<=5?"low":""),edit];
      const remove=button("Delete",async()=>{
        if(!confirm("Delete "+p.productName+"?")) return;
        try {await api("/manage/products/"+p.productId,"DELETE");await reload("Product deleted.");}
        catch(e){notify(e.message,true);}
      },"danger");
      return [p.productId,p.productName,money(p.price),p.discount+"%",p.stock,actions(edit,remove)];
    });
    results.replaceChildren(table(inventory?["ID","Product","Stock","Level","Action"]:["ID","Product","Price","Discount","Stock","Actions"],rows));
  }
  search.addEventListener("input",render);render();
  return [heading(inventory?"Inventory":"Products",inventory?"Review stock and update quantities.":"Manage your product catalogue.",
    inventory?null:button("Add product",()=>productForm(null),"primary")),content];
}
function customerForm(c) {
  modal(c?"Edit customer":"Add customer",[
    field("Name","name","text",c?.name||"",{required:true,maxLength:255}),
    field("Email","email","email",c?.email||"",{required:true,maxLength:255}),
    field("Phone","phone","tel",c?.phone||"",{maxLength:255})
  ],async data=>{
    await api("/manage/customers"+(c?"/"+c.customerId:""),c?"PUT":"POST",
      Object.fromEntries(data));
    await reload("Customer saved.");
  });
}
async function customers() {
  const list=await api("/manage/customers"), p=panel("Customer list");
  p.append(table(["ID","Name","Email","Phone","Action"],list.map(c=>[
    c.customerId,c.name,c.email,c.phone,button("Edit",()=>customerForm(c))
  ])));
  return [heading("Customers","Add and update customer details.",button("Add customer",()=>customerForm(null),"primary")),p];
}
async function orderForm() {
  try {
    const [customers,products]=await Promise.all([api("/manage/customers"),api("/products")]);
    if(!customers.length){notify("Add a customer before creating an order.",true);return;}
    const select=el("select");select.name="customerId";select.required=true;
    customers.forEach(c=>{const o=el("option",c.name);o.value=c.customerId;select.append(o);});
    const customerLabel=el("label","Customer");customerLabel.append(select);
    const lines=el("div"), add=button("Add item",()=>addLine());
    function addLine(){
      const row=el("div",undefined,"line-input"), pl=el("label","Product"), ps=el("select");
      ps.required=true;ps.className="line-product";
      products.filter(p=>p.stock>0).forEach(p=>{const o=el("option",p.productName+" · "+money(discounted(p))+" · "+p.stock+" left");o.value=p.productId;ps.append(o);});
      pl.append(ps);
      const q=field("Qty","quantity","number",1,{required:true,min:"1",step:"1"});
      const remove=button("Remove",()=>row.remove());
      row.append(pl,q,remove);lines.append(row);
    }
    addLine();
    modal("Create order",[customerLabel,lines,add],async()=>{
      const rows=[...lines.querySelectorAll(".line-input")];
      if(!rows.length) throw new Error("Add at least one item.");
      const items=rows.map(r=>({productId:Number(r.querySelector(".line-product").value),
        quantity:Number(r.querySelector("input").value),price:0}));
      if(items.some(i=>!i.productId||!Number.isInteger(i.quantity)||i.quantity<1))
        throw new Error("Choose a product and valid quantity for each item.");
      const order=await api("/manage/orders","POST",{customerId:Number(select.value),items});
      await reload("Order #"+order.orderId+" created.");
    },"Place order");
  } catch(e){notify(e.message,true);}
}
function orderDetails(o) {
  const detail=el("div");
  detail.append(el("p","Customer: "+o.customerName),el("p","Status: "+o.status),el("p","Total: "+money(o.totalAmount)));
  const list=el("ul",undefined,"detail-list");
  o.items.forEach(i=>list.append(el("li",i.productName+" · "+i.quantity+" × "+money(i.unitPrice)+" = "+money(i.amount))));
  detail.append(list);
  const dialog=$("#dialog");$("#dialog-title").textContent="Order #"+o.orderId;
  const form=$("#dialog-form");form.onsubmit=e=>{e.preventDefault();dialog.close();};
  const close=el("button","Done","primary");close.type="submit";form.replaceChildren(detail,close);dialog.showModal();
}
async function orderPage() {
  const p=panel("Order history");
  const filters=el("div",undefined,"list-controls");
  const label=el("label","Filter by status"), select=el("select");
  for(const status of ["","Ordered","Shipped","Delivered","Cancelled"]) {
    const option=el("option",status || "All orders");
    option.value=status; select.append(option);
  }
  select.value=orderStatus;
  label.append(select);
  const searchLabel=el("label","Search order ID or customer");
  const search=el("input");
  search.type="search"; search.value=orderSearch; search.placeholder="Enter an ID or name";
  searchLabel.append(search); filters.append(label,searchLabel);
  const results=el("div"), paging=el("div",undefined,"pagination");
  p.append(filters,results,paging);
  let requestNumber=0, timer;
  async function load() {
    const current=++requestNumber;
    const params=new URLSearchParams({page:String(orderPageIndex),size:"10"});
    if(orderStatus) params.set("status",orderStatus);
    if(orderSearch) params.set("search",orderSearch);
    results.replaceChildren(el("p","Loading orders…","muted"));
    paging.replaceChildren();
    try {
      const data=await api("/manage/orders/page?"+params);
      if(current!==requestNumber) return;
      const rows=data.items.map(o=>{
        const controls=[button("Details",()=>orderDetails(o))];
        const next=o.status==="Ordered"?["Shipped","Cancelled"]:o.status==="Shipped"?["Delivered"]:[];
        for(const status of next) controls.push(button(status==="Cancelled"?"Cancel":status,async()=>{
          if(status==="Cancelled"&&!confirm("Cancel order #"+o.orderId+" and restore stock?")) return;
          try {await api("/manage/orders/"+o.orderId+"/status","PATCH",{status});await reload("Order updated.");}
          catch(e){notify(e.message,true);}
        },status==="Cancelled"?"danger":"secondary"));
        return [o.orderId,o.customerName,o.createdAt?new Date(o.createdAt).toLocaleDateString():"—",
          tag(o.status,o.status),money(o.totalAmount),actions(...controls)];
      });
      results.replaceChildren(table(["ID","Customer","Date","Status","Total","Actions"],rows));
      const previous=button("Previous",()=>{orderPageIndex--;load();});
      const next=button("Next",()=>{orderPageIndex++;load();});
      previous.disabled=data.page===0;
      next.disabled=data.page+1>=data.totalPages;
      paging.replaceChildren(previous,el("span",data.totalElements
        ? "Page "+(data.page+1)+" of "+data.totalPages+" · "+data.totalElements+" orders"
        : "0 orders","muted"),next);
    } catch(e) {
      if(current===requestNumber) results.replaceChildren(el("p",e.message,"form-error"),button("Retry",load));
    }
  }
  select.addEventListener("change",()=>{
    clearTimeout(timer); orderStatus=select.value; orderPageIndex=0; load();
  });
  search.addEventListener("input",()=>{
    orderSearch=search.value.trim(); orderPageIndex=0; ++requestNumber;
    clearTimeout(timer); timer=setTimeout(load,300);
  });
  await load();
  return [heading("Orders","Place orders and update their status.",button("Create order",orderForm,"primary")),p];
}

function downloadMonthlyCsv(months) {
  const lines=["Month,Orders,Order value (INR)",
    ...months.map(m=>[m.month,m.orders,Number(m.value).toFixed(2)].join(","))];
  const url=URL.createObjectURL(new Blob([lines.join("\r\n")],{type:"text/csv;charset=utf-8"}));
  const link=el("a"); link.href=url; link.download="monthly-order-report.csv";
  document.body.append(link); link.click(); link.remove();
  setTimeout(()=>URL.revokeObjectURL(url),1000);
}

async function reports() {
  const params=new URLSearchParams();
  if(reportFrom) params.set("from",reportFrom);
  if(reportTo) params.set("to",reportTo);
  const d=await api("/manage/reports"+(params.size?"?"+params:""));
  const filter=panel("Report dates"), controls=el("div",undefined,"list-controls");
  const from=field("From","from","date",reportFrom), to=field("To","to","date",reportTo);
  const apply=button("Apply dates",()=>{
    const a=from.querySelector("input").value, b=to.querySelector("input").value;
    if(a && b && a>b){notify("The start date must be on or before the end date.",true);return;}
    reportFrom=a; reportTo=b; notify(""); navigate();
  },"primary");
  const reset=button("Clear dates",()=>{reportFrom="";reportTo="";notify("");navigate();});
  controls.append(from,to,apply,reset);filter.append(controls,el("p","Dates use India time (Asia/Kolkata).","subtext"));
  const p=panel("Monthly order summary");
  const exportButton=button("Download CSV",()=>downloadMonthlyCsv(d.months));
  exportButton.disabled=!d.months.length;
  p.append(el("p","Cancelled orders and older orders without a recorded date are excluded from monthly totals.","muted"),
    table(["Month","Orders","Order value"],d.months.map(m=>[m.month,m.orders,money(m.value)])),exportButton);
  const status=panel("Orders by status");status.append(bars(Object.entries(d.statuses)));
  return [heading("Reports","Review order value and delivered sales."),
    metrics([["Active order value",money(d.orderValue)],["Delivered sales",money(d.deliveredSales)],["Orders",d.orders],["Low stock",d.lowStock]]),
    filter,p,status];
}
const views={dashboard,products:()=>productPage(),inventory:()=>productPage(true),customers,orders:orderPage,reports};
window.addEventListener("hashchange",()=>{notify("");navigate();});
navigate();
