const http = require("http");
const crypto = require("crypto");

const PORT = process.env.PORT || 8787;
const DEFAULT_KEY = "7FdldnjVKDQt7JwzEeKQE1E5zrdK5iN8WZuggtQLfdo";
const SPKI_PREFIX = Buffer.from("302a300506032b6570032100", "hex");

function json(res, code, data) {
  res.writeHead(code, { "Content-Type": "application/json" });
  res.end(JSON.stringify(data));
}

function readBody(req) {
  return new Promise((resolve) => {
    let raw = "";
    req.on("data", (c) => (raw += c));
    req.on("end", () => resolve(raw));
  });
}

http.createServer(async (req, res) => {
  if (req.method === "GET" && req.url === "/health") {
    return json(res, 200, { ok: true, version: "1.5", keyId: DEFAULT_KEY });
  }
  if (req.method === "POST" && req.url === "/v1.5/verify") {
    try {
      const body = JSON.parse(await readBody(req));
      const keyB64 = body.keyId || DEFAULT_KEY;
      const pubRaw = Buffer.from(keyB64, "base64url");
      const pubKey = crypto.createPublicKey({
        key: Buffer.concat([SPKI_PREFIX, pubRaw]),
        format: "der",
        type: "spki",
      });
      const sig = Buffer.from(body.signature || "", "base64url");
      const valid = crypto.verify(null, Buffer.from(body.payload || "", "utf8"), pubKey, sig);
      return json(res, 200, { valid, keyId: keyB64, algorithm: "Ed25519" });
    } catch (e) {
      return json(res, 400, { valid: false, error: e.message });
    }
  }
  return json(res, 404, { error: "Not found" });
}).listen(PORT, () => console.log("CashPointF Cloud v1.5 listening on :" + PORT));
