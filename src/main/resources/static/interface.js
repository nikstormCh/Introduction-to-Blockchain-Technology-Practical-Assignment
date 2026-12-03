"use strict";

const element = id => document.getElementById(id);
let selectedRequestId = null;

async function responseJson(response) {
    const body = await response.json().catch(() => ({}));
    if (!response.ok) {
        throw new Error(body.error || body.detail || body.message || ("HTTP error " + response.status));
    }
    return body;
}

async function runForm(form, resultId, action) {
    const button = form.querySelector('button[type="submit"]');
    button.disabled = true;
    element(resultId).textContent = "Working…";
    try {
        await action();
    } catch (error) {
        element(resultId).textContent = error.message || "Could not complete the operation.";
    } finally {
        button.disabled = false;
    }
}

async function loadSettings() {
    try {
        const settings = await responseJson(await fetch("/api/interface"));
        element("mode").textContent = settings.operator ? "Operator mode" : "Independent verification";
        element("operator").hidden = !settings.operator;
        element("registry-settings").textContent = "Expected chain ID: " + settings.chainId +
            ", registry: " + (settings.registryAddress || "not configured") + ", required confirmations: " + settings.confirmations;
    } catch (error) {
        element("mode").textContent = "Could not load settings. " + error.message;
    }
}

element("request-form").addEventListener("submit", event => {
    event.preventDefault();
    element("receipt-details").hidden = true;
    runForm(event.currentTarget, "request-result", async () => {
        const result = await responseJson(await fetch("/api/requests", {
            method: "POST", headers: {"Content-Type": "application/json"},
            body: JSON.stringify({text: element("request-text").value})
        }));
        const model = result.modelExecution;
        const submission = result.blockchainSubmission;
        const lines = [
            "Request ID: " + result.acceptedRequestId,
            "Request acceptance: ACCEPTED",
            "Model execution: " + model.executionStatus,
            model.modelResponse || model.failureDescription || "",
            "Model outcome saved: " + (result.modelOutcomeSaved ? "yes" : "no"),
            "Blockchain submission: " + submission.submissionStatus,
            submission.explanation,
            "Submission outcome saved: " + (submission.outcomeSaved ? "yes" : "no")
        ];
        if (submission.reference) lines.push("Transaction hash: " + submission.reference.transactionHash);
        element("request-result").textContent = lines.join("\n");
        element("receipt").textContent = JSON.stringify(result.signedReceipt, null, 2);
        element("receipt-details").hidden = false;
        element("request-id").value = result.acceptedRequestId;
        selectedRequestId = null;
        element("disclosure-form").hidden = true;
        element("lookup-result").textContent = "";
        element("disclosure-result").textContent = "";
    });
});

element("lookup-form").addEventListener("submit", event => {
    event.preventDefault();
    selectedRequestId = null;
    element("disclosure-form").hidden = true;
    element("disclosure-result").textContent = "";
    runForm(event.currentTarget, "lookup-result", async () => {
        const requestId = element("request-id").value.trim();
        const result = await responseJson(await fetch("/api/requests/" + encodeURIComponent(requestId)));
        element("message-position").replaceChildren(...result.messages.map(message => {
            const option = document.createElement("option");
            option.value = message.position;
            option.textContent = message.position + " — " + message.role;
            return option;
        }));
        selectedRequestId = result.acceptedRequestId;
        const submission = result.blockchainSubmission;
        element("lookup-result").textContent = "Messages: " + result.messages.length +
            "\nBlockchain submission: " + submission.submissionStatus + "\n" + submission.explanation;
        element("disclosure-form").hidden = false;
    });
});

element("request-id").addEventListener("input", () => {
    selectedRequestId = null;
    element("disclosure-form").hidden = true;
});

element("disclosure-form").addEventListener("submit", event => {
    event.preventDefault();
    runForm(event.currentTarget, "disclosure-result", async () => {
        if (!selectedRequestId) throw new Error("Load a request before downloading a disclosure package.");
        const position = element("message-position").value;
        const response = await fetch("/api/requests/" + selectedRequestId + "/disclosures/" + position);
        if (!response.ok) await responseJson(response);
        const url = URL.createObjectURL(await response.blob());
        const link = document.createElement("a");
        link.href = url;
        link.download = "disclosure-" + selectedRequestId + "-" + position + ".json";
        document.body.appendChild(link);
        link.click();
        link.remove();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
        element("disclosure-result").textContent = "Disclosure package ready to download.";
    });
});

element("verification-form").addEventListener("submit", event => {
    event.preventDefault();
    const form = event.currentTarget;
    runForm(form, "verification-result", async () => {
        const result = await responseJson(await fetch("/api/verifications", {method: "POST", body: new FormData(form)}));
        element("verification-result").textContent = "Status: " + result.status +
            "\nChecked at (UTC): " + result.checkedAtUtc + "\n" + result.explanation;
    });
});

loadSettings();
