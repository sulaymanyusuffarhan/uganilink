import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {parseSync} from '@babel/core';
import vm from 'node:vm';

test('route-change scroll effect does not return the browser scroll result as cleanup', () => {
  const source = readFileSync('src/main.jsx', 'utf8');
  const ast = parseSync(source, {configFile:false, babelrc:false, parserOpts:{plugins:['jsx']}});
  const scroll = ast.program.body.find(n => n.type === 'FunctionDeclaration' && n.id.name === 'Scroll');
  const effect = scroll.body.body.find(n => n.type === 'ExpressionStatement' && n.expression.callee?.name === 'useEffect');
  assert.ok(effect, 'Scroll must register its route-change effect');
  const callback = effect.expression.arguments[0];
  const calls = [];
  const invoke = vm.runInNewContext(`(${source.slice(callback.start, callback.end)})`, {
    window: {scrollTo: (...args) => { calls.push(args); return Promise.resolve(); }}
  });
  assert.equal(invoke(), undefined, 'React effects may only return a cleanup function or undefined');
  assert.deepEqual(calls, [[0, 0]]);
  assert.equal(effect.expression.arguments[1].elements[0].name, 'pathname');
});
