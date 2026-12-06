"use strict";

const endpoint = window.location.pathname;
const table = document.getElementById("table");
const menu = document.getElementById("menu");
const menuState = document.getElementById("menu-state");
const reload = document.getElementById("reload");
const order = document.getElementById("order");
const selection = document.getElementById("selection");
const total = document.getElementById("total");
const note = document.getElementById("note");
const send = document.getElementById("send");
const result = document.getElementById("result");
const currency = new Intl.NumberFormat("vi-VN", { style: "currency", currency: "VND" });
const quantities = new Map();
let catalog = [];
let categories = [];
let sending = false;
let retry;

function element(tag, text, className) {
    const node = document.createElement(tag);
    if (text !== undefined) node.textContent = text;
    if (className) node.className = className;
    return node;
}

function showResult(text, error = false) {
    result.textContent = text;
    result.classList.toggle("error", error);
    result.hidden = false;
    result.focus();
}

function renderSelection() {
    selection.replaceChildren();
    let amount = 0n;
    for (const dish of catalog) {
        const count = quantities.get(dish.id);
        if (!count) continue;
        const line = BigInt(dish.price) * BigInt(count);
        selection.append(element("li", dish.name + " × " + count + " · " + currency.format(line)));
        amount += line;
    }
    total.textContent = "Tổng tạm tính " + currency.format(amount);
    send.disabled = sending || quantities.size === 0;
}

function dishRow(dish) {
    const row = element("li", undefined, "dish");
    const details = element("div");
    details.append(element("h3", dish.name), element("p", currency.format(BigInt(dish.price)), "price"));
    const controls = element("div", undefined, "controls");
    const minus = element("button", "−");
    const count = element("output", "", "quantity");
    const plus = element("button", "+");
    minus.type = plus.type = "button";
    minus.setAttribute("aria-label", "Bớt " + dish.name);
    plus.setAttribute("aria-label", "Thêm " + dish.name);
    count.setAttribute("aria-label", "Số lượng " + dish.name);
    function update() {
        const number = quantities.get(dish.id) || 0;
        count.textContent = String(number);
        minus.disabled = sending || number === 0;
        plus.disabled = sending || number >= 30;
    }
    function change(delta) {
        if (sending) return;
        const next = (quantities.get(dish.id) || 0) + delta;
        if (next) quantities.set(dish.id, next);
        else quantities.delete(dish.id);
        update();
        renderSelection();
    }
    minus.addEventListener("click", () => change(-1));
    plus.addEventListener("click", () => change(1));
    update();
    controls.append(minus, count, plus);
    row.append(details, controls);
    return row;
}

function renderMenu() {
    menu.replaceChildren();
    for (const category of categories) {
        const dishes = catalog.filter(item => item.category === category.id);
        if (!dishes.length) continue;
        const group = element("section", undefined, "menu-group");
        const list = element("ul", undefined, "dishes");
        list.append(...dishes.map(dishRow));
        group.append(element("h2", category.name), list);
        menu.append(group);
    }
    order.hidden = catalog.length === 0;
    note.disabled = sending;
    renderSelection();
}

async function loadMenu() {
    reload.hidden = true;
    menuState.hidden = false;
    menuState.textContent = "Đang tải thực đơn…";
    try {
        const response = await fetch(endpoint + "/menu");
        if (!response.ok) throw new Error(await response.text());
        const data = await response.json();
        table.textContent = data.table;
        catalog = data.items;
        categories = data.categories;
        for (const id of quantities.keys()) {
            if (!catalog.some(item => item.id === id)) quantities.delete(id);
        }
        menuState.textContent = "Thực đơn hiện chưa có món.";
        menuState.hidden = catalog.length > 0;
        renderMenu();
    } catch (error) {
        menuState.textContent = "Chưa tải được thực đơn. " + error.message;
        reload.hidden = false;
    }
}

async function submit() {
    if (!quantities.size || sending) return;
    if (quantities.size > 30) {
        showResult("Mỗi yêu cầu có thể gửi tối đa 30 món khác nhau.", true);
        return;
    }
    const payload = {
        items: catalog.filter(dish => quantities.has(dish.id))
            .map(dish => ({ id: dish.id, price: dish.price, quantity: quantities.get(dish.id) })),
        note: note.value.trim()
    };
    const key = JSON.stringify(payload);
    if (!retry || retry.key !== key) {
        const bytes = crypto.getRandomValues(new Uint8Array(16));
        const id = Array.from(bytes, byte => byte.toString(16).padStart(2, "0")).join("");
        retry = { key, id };
    }
    sending = true;
    renderMenu();
    try {
        const response = await fetch(endpoint + "/orders", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ ...payload, id: retry.id })
        });
        const message = await response.text();
        if (response.ok) {
            retry = undefined;
            quantities.clear();
            note.value = "";
            showResult(message);
        } else {
            showResult(message, true);
            if (response.status === 409) await loadMenu();
        }
    } catch {
        showResult("Chưa nhận được phản hồi. Bấm Gửi món để thử lại.", true);
    } finally {
        sending = false;
        renderMenu();
    }
}

reload.addEventListener("click", loadMenu);
send.addEventListener("click", submit);
loadMenu();
