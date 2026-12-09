// Run with Node from the repository root. Exercise the actual offline page parser.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const html = fs.readFileSync('concept/new-basin-concepts.html', 'utf8');
for (const [,script] of html.matchAll(/<script>([\s\S]*?)<\/script>/g)) new vm.Script(script);
const context = vm.createContext({finderRules:'0.9.4'});
vm.runInContext(html.slice(html.indexOf('const rootbankSites094'),html.indexOf('const rootbankSites =')) +
    html.slice(html.indexOf('function parseRootbankScan'),html.indexOf('function basinCell(')), context);
const sites = vm.runInContext('rootbankSites094[12345]', context);
const stops = vm.runInContext('rootbankStops094[12345]', context);
const log = [
    'RATE seed 12345 basins 49 rolled 45 sites 35 built 35',
    'SCAN 12345 0.9.4 ' + JSON.stringify(stops),
    'DETAIL "12345": ' + JSON.stringify(sites),
    'CHECK OK'
].join('\n');
const parse = data => context.parseRootbankScan(data,12345n);
assert.equal(parse(log).locations.size,35);
assert.equal(parse(log).stops.size,29);
assert.equal(parse(log).stops.get('-2,-3'),'ruin');
assert.throws(() => parse(log.replace('SCAN ','OLD ')));
assert.throws(() => parse(log.replace('SCAN 12345','SCAN 42')));
assert.throws(() => parse(log.replace('"ruin"','"town"')));
context.finderRules='0.8.2';
assert.throws(() => parse(log));
assert.throws(() => parse(log.replace('0.9.4','0.8.2')));
assert.equal(parse('RATE seed 12345 basins 9 rolled 0 sites 0 built 0\nSCAN 12345 0.8.2 {}\nDETAIL "12345": {}\nCHECK OK').locations.size,0);
console.log('Finder checks passed');
