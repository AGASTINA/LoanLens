const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const test = require("node:test");
const vm = require("node:vm");

const sourcePath = path.resolve(__dirname, "../../main/resources/loanlens/app.js");
const source = fs.readFileSync(sourcePath, "utf8");

function createHarness() {
  const nodes = new Map();
  const node = selector => {
    if (!nodes.has(selector)) {
      nodes.set(selector, {
        innerHTML: "", textContent: "", value: "", hidden: false,
        dataset: {}, addEventListener() {}, querySelectorAll() { return []; }
      });
    }
    return nodes.get(selector);
  };
  const context = {
    document: {
      querySelector: node,
      querySelectorAll: () => []
    },
    fetch: async url => {
      const body = String(url).includes("/api/dashboard")
        ? { businessDate: "2026-12-19", businessDateSimulationEnabled: false,
          productPipeline: { rows: [] }, recentApplications: [], overdueCount: 0 }
        : { rows: [] };
      return {
        ok: true,
        headers: { get: () => "application/json" },
        json: async () => body
      };
    },
    URLSearchParams,
    Intl,
    setTimeout,
    clearTimeout,
    encodeURIComponent,
    Map
  };
  vm.runInNewContext(source, context);
  return { context, nodes };
}

test("customer page keeps search and registration controls when the API fails", async () => {
  const { context, nodes } = createHarness();
  await new Promise(resolve => setImmediate(resolve));
  context.fetch = async () => ({
    ok: false,
    headers: { get: () => "application/json" },
    json: async () => ({ error: "Database unavailable" })
  });

  await vm.runInNewContext("renderCustomers()", context);

  assert.match(nodes.get("#workspace").innerHTML, /customer-query/);
  assert.match(nodes.get("#workspace").innerHTML, /customer-form/);
  assert.match(nodes.get("#customer-results").innerHTML, /Database unavailable/);
});

test("applications page keeps search and filters when customer loading fails", async () => {
  const { context, nodes } = createHarness();
  await new Promise(resolve => setImmediate(resolve));
  context.fetch = async () => ({
    ok: false,
    headers: { get: () => "application/json" },
    json: async () => ({ error: "Database unavailable" })
  });

  await vm.runInNewContext("renderApplications()", context);

  assert.match(nodes.get("#workspace").innerHTML, /application-query/);
  assert.match(nodes.get("#workspace").innerHTML, /application-product/);
  assert.match(nodes.get("#application-results").innerHTML, /Database unavailable/);
  assert.match(nodes.get("#draft-container").innerHTML, /Database unavailable/);
});

test("API route errors are presented without raw server wording", async () => {
  const { context } = createHarness();
  await new Promise(resolve => setImmediate(resolve));
  context.fetch = async () => ({
    ok: false,
    status: 404,
    headers: { get: () => "application/json" },
    json: async () => ({ error: "API route not found" })
  });
  await assert.rejects(
    vm.runInNewContext('api("/api/automation/history")', context),
    /This feature is unavailable/
  );
});

test("a non-JSON Vercel fallback reports that the Java backend is unavailable", async () => {
  const { context } = createHarness();
  await new Promise(resolve => setImmediate(resolve));
  context.fetch = async () => ({
    ok: true,
    status: 200,
    headers: { get: () => "text/html" }
  });
  await assert.rejects(
    vm.runInNewContext('api("/api/dashboard")', context),
    /backend.*frontend only/i
  );
});
