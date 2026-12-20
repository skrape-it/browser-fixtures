import {delay} from './support.js';
const form = document.querySelector('form');
window.skrapeFixtureTransform = name => name + '-javascript';
form.addEventListener('input', event => {
    form.dataset.trustedInput = String(event.isTrusted);
});
form.addEventListener('keydown', event => {
    if (event.key === 'Enter') form.dataset.trustedEnter = String(event.isTrusted);
});
form.querySelector('button').addEventListener('click', event => {
    form.dataset.trustedClick = String(event.isTrusted);
});
form.addEventListener('submit', event => {
    event.preventDefault();
    append('submitted', 'submitted:' + new FormData(form).get('name'));
});
await delay(80);
append('ready', await (await fetch('/message')).text());

function append(id, text) {
    const element = document.createElement('p');
    element.id = id;
    element.textContent = text;
    document.body.append(element);
}
