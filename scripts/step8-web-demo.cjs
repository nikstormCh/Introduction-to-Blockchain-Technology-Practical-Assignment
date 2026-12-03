"use strict";

const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const net = require("node:net");
const {spawn} = require("node:child_process");
const {once} = require("node:events");
const {chromium} = require("playwright");

const [phase, output, run, classPath, mode] = process.argv.slice(2);
const app = "ee.ut.proofofprompt.proof_of_prompt.";
const directory = path.resolve(__dirname, "..");
const wait = ms => new Promise(resolve => setTimeout(resolve, ms));
const artifact = name => path.join(output, name);
const save = (name, data) => fs.writeFileSync(artifact(name), JSON.stringify(data, null, 2), {flag: "wx"});

async function operator(page) {
    await page.locator("#request-text").fill("Name one colour of the Estonian flag.");
    const pending = page.waitForResponse(resp => resp.url().endsWith("/api/requests") && resp.request().method() === "POST",
        {timeout: 75000});
    await page.locator("#request-form button").click();
    const response = await pending;
    const result = await response.json();
    save("submission.json", result);
    assert.equal(response.status(), 201);
    assert.equal(result.blockchainSubmission.submissionStatus, "SUBMITTED");
    assert.equal(result.blockchainSubmission.outcomeSaved, true);
    assert.equal(result.modelOutcomeSaved, true);
    assert.equal(result.modelExecution.executionStatus, "SUCCEEDED", result.modelExecution.failureDescription);
    await page.locator("#lookup-form button").click();
    await page.locator("#message-position").selectOption("1");
    const downloading = page.waitForEvent("download");
    await page.locator("#disclosure-form button").click();
    await (await downloading).saveAs(artifact("disclosure.json"));
    const disclosed = JSON.parse(fs.readFileSync(artifact("disclosure.json"), "utf8"));
    assert.equal(disclosed.message.content, "Name one colour of the Estonian flag.");
    assert.equal(disclosed.blockchainReference.transactionHash, result.blockchainSubmission.reference.transactionHash);
    await page.locator("#disclosure-result").filter({hasText: "Disclosure package ready to download."}).waitFor();
    await page.screenshot({path: artifact("operator.png"), fullPage: true});
}

async function investigator(page) {
    const id = JSON.parse(fs.readFileSync(artifact("submission.json"), "utf8")).acceptedRequestId;
    const original = JSON.parse(fs.readFileSync(artifact("disclosure.json"), "utf8"));
    original.message.content += " Modified.";
    save("altered.json", original);
    await page.locator("#expected-id").fill(id);
    await page.locator("#certificate-file").setInputFiles(artifact("signer.cer"));
    for (const [file, status] of [["disclosure.json", "VALID"], ["altered.json", "INVALID"]]) {
        await page.locator("#package-file").setInputFiles(artifact(file));
        const pending = page.waitForResponse(resp => resp.url().endsWith("/api/verifications"));
        await page.locator("#verification-form button").click();
        const result = await (await pending).json();
        assert.equal(result.status, status);
        await page.locator("#verification-result").filter({hasText: "Status: " + status}).waitFor();
        save(status + ".json", result);
        await page.screenshot({path: artifact(status + ".png"), fullPage: true});
    }
}

async function runDemo() {
    const socket = net.createServer();
    socket.listen(0, "127.0.0.1");
    await once(socket, "listening");
    const port = socket.address().port;
    await new Promise(resolve => socket.close(resolve));
    const base = "http://127.0.0.1:" + port;
    const verifier = phase === "Investigator";
    const target = verifier ? "verification.InvestigatorApplication" : "workflow.StepEightOperator";
    const javaEnv = {...process.env, PROOF_STEP8_PROVIDER: mode};
    const publicEnv = {...process.env};
    for (const key of Object.keys(publicEnv)) {
        if (/^(SPRING_|PROOF_|GROQ_|PGPASSWORD)/i.test(key) && !key.startsWith("PROOF_BLOCKCHAIN_")) delete publicEnv[key];
    }
    const cp = verifier ? classPath : path.join(directory, "target/test-classes") + path.delimiter + classPath;
    const args = ["-cp", cp, app + target, "--server.port=" + port];
    const logs = fs.openSync(path.join(run, phase + ".log"), "w");
    const server = spawn("java", args, {cwd: directory, windowsHide: true, env: verifier ? publicEnv : javaEnv, stdio: ["ignore", logs, logs]});
    let browser;
    try {
        let ready = false;
        for (let i = 0; i < 160; i++) {
            if (server.exitCode !== null) throw new Error(fs.readFileSync(path.join(run, phase + ".log"), "utf8").slice(-5000));
            try {
                const response = await fetch(base + "/api/interface", {signal: AbortSignal.timeout(1000)});
                ready = response.ok && (await response.json()).operator === !verifier;
            } catch {}
            if (ready) break;
            await wait(250);
        }
        assert.ok(ready, phase + " startup timed out");
        browser = await chromium.launch({channel: "msedge", headless: true, env: publicEnv});
        const page = await browser.newPage({viewport: {width: 1060, height: 900}});
        await page.goto(base);
        await page.locator("#mode").filter({hasText: verifier ? "Independent verification" : "Operator mode"}).waitFor();
        if (verifier) await investigator(page);
        else await operator(page);
    } finally {
        if (browser) await browser.close();
        if (server.exitCode === null && server.signalCode === null) {
            const stopped = once(server, "exit");
            server.kill();
            await stopped;
        }
        fs.closeSync(logs);
    }
}
runDemo().catch(error => { console.error(error.message); process.exitCode = 1; });
