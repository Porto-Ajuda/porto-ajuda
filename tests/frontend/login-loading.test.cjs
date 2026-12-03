const { readFile } = require("node:fs/promises");
const { resolve } = require("node:path");
const vm = require("node:vm");
const test = require("node:test");
const assert = require("node:assert/strict");

const ler = path => readFile(resolve(__dirname, "../..", path), "utf8");

async function criarFormulario({ valido = true, postLogin = async () => {} } = {}) {
    const js = await ler("public/components/login.js");
    const inicio = js.indexOf("    if (formLogin) {", js.indexOf("// ---------- LOGIN ----------"));
    const fim = js.indexOf("    // ---------- ENVIO DO LOGIN ----------", inicio);
    assert.ok(inicio >= 0 && fim > inicio, "login submit handler should be present");

    const atributos = new Map();
    const rotulo = { textContent: "Fazer login" };
    const spinner = { hidden: true };
    const botao = {
        disabled: false,
        querySelector(seletor) {
            if (seletor === "[data-login-label]") return rotulo;
            if (seletor === ".login-loading-spinner") return spinner;
            return null;
        },
        setAttribute(nome, valor) {
            atributos.set(nome, valor);
        },
        removeAttribute(nome) {
            atributos.delete(nome);
        }
    };
    const formulario = {
        addEventListener(tipo, listener) {
            if (tipo === "submit") this.submit = listener;
        },
        querySelector() {
            return botao;
        },
        reportValidity() {
            return valido;
        }
    };

    vm.runInNewContext(js.slice(inicio, fim), {
        formLogin: formulario,
        document: {
            getElementById(id) {
                return id === "email-login"
                    ? { value: "  teste@example.invalid " }
                    : { value: "senha-mockada" };
            }
        },
        lembrarDeMim: { checked: true },
        postLogin
    });

    return {
        formulario,
        botao,
        rotulo,
        spinner,
        atributos,
        submeter() {
            let prevenido = false;
            const resultado = formulario.submit({
                preventDefault() {
                    prevenido = true;
                }
            });
            return { prevenido, resultado };
        }
    };
}

test("login loading markup is initially accessible and respects reduced motion", async () => {
    const html = await ler("public/pages/login.html");
    const css = await ler("public/styles/login.css");

    assert.match(html, /data-login-label aria-live="polite" aria-atomic="true">Fazer login/);
    assert.match(html, /class="login-loading-spinner" aria-hidden="true" hidden/);
    assert.match(css, /prefers-reduced-motion: reduce[\s\S]*?login-loading-spinner[\s\S]*?animation: none/);
});

test("invalid submission stays idle; valid and repeated submissions share one loading request", async () => {
    let chamadas = 0;
    let usuarioEnviado;
    let concluir;
    const pendente = new Promise(resolve => {
        concluir = resolve;
    });
    const invalid = await criarFormulario({
        valido: false,
        postLogin: () => {
            chamadas += 1;
            return pendente;
        }
    });

    const envioInvalido = invalid.submeter();
    await envioInvalido.resultado;
    assert.equal(envioInvalido.prevenido, true);
    assert.equal(chamadas, 0);
    assert.equal(invalid.rotulo.textContent, "Fazer login");
    assert.equal(invalid.botao.disabled, false);
    assert.equal(invalid.spinner.hidden, true);

    const valid = await criarFormulario({
        postLogin: usuario => {
            chamadas += 1;
            usuarioEnviado = usuario;
            return pendente;
        }
    });
    const primeiroEnvio = valid.submeter();

    assert.equal(primeiroEnvio.prevenido, true);
    assert.equal(valid.rotulo.textContent, "Conectando...");
    assert.equal(valid.botao.disabled, true);
    assert.equal(valid.atributos.get("aria-busy"), "true");
    assert.equal(valid.spinner.hidden, false);
    assert.equal(chamadas, 1);
    assert.equal(usuarioEnviado.email, "teste@example.invalid");
    assert.equal(usuarioEnviado.senha, "senha-mockada");
    assert.equal(usuarioEnviado.lembrarDeMim, true);

    const envioRepetido = valid.submeter();
    await envioRepetido.resultado;
    assert.equal(chamadas, 1);

    concluir();
    await primeiroEnvio.resultado;
    assert.equal(valid.rotulo.textContent, "Fazer login");
    assert.equal(valid.botao.disabled, false);
    assert.equal(valid.atributos.has("aria-busy"), false);
    assert.equal(valid.spinner.hidden, true);
});

test("mocked HTTP failure and rejected login restore the button and allow recovery", async () => {
    let tentativas = 0;
    let rejeitar = false;
    const formulario = await criarFormulario({
        postLogin: () => {
            tentativas += 1;
            return rejeitar
                ? Promise.reject(new Error("network failure"))
                : Promise.resolve({ status: 401 });
        }
    });

    await formulario.submeter().resultado;
    assert.equal(tentativas, 1);
    assert.equal(formulario.rotulo.textContent, "Fazer login");
    assert.equal(formulario.botao.disabled, false);
    assert.equal(formulario.atributos.has("aria-busy"), false);
    assert.equal(formulario.spinner.hidden, true);

    rejeitar = true;
    await assert.rejects(formulario.submeter().resultado, /network failure/);
    assert.equal(tentativas, 2);
    assert.equal(formulario.rotulo.textContent, "Fazer login");
    assert.equal(formulario.botao.disabled, false);
    assert.equal(formulario.atributos.has("aria-busy"), false);
    assert.equal(formulario.spinner.hidden, true);

    rejeitar = false;
    await formulario.submeter().resultado;
    assert.equal(tentativas, 3);
    assert.equal(formulario.botao.disabled, false);
});
