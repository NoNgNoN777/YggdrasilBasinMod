// node tools/village/compare-rules.cjs build
// Save each full seed log as <rules>-<seed>.log before running the other rule set.
const fs = require('node:fs');
const assert = require('node:assert/strict');
const seeds = ['906265781', '538053204', '212788342'];
function survey(rule) {
  const doors = [];
  let total = 0, towns = 0, piers = 0, ruins = 0, large = 0;
  for (const seed of seeds) {
    const log = fs.readFileSync((process.argv[2] || 'build') + '/' + rule + '-' + seed + '.log', 'utf8');
    assert.match(log, /^CHECK OK$/m);
    assert.ok(log.includes('SIZES seed ' + seed + ' rules ' + rule + ' '));
    const [,id,n,t,p,r] = log.match(/^LANDINGS seed (-?\d+) basins (\d+) towns (\d+): town landings planned \d+ built (\d+), abandoned planned \d+ built (\d+)/m);
    assert.equal(id,seed);
    assert.equal(+n,225);
    const counts = JSON.parse(log.match(/^DOORS (.*)$/m)[1]);
    assert.equal(counts.length,+t);
    doors.push(...counts);
    const big = [...log.match(/^SIZES .*$/m)[0].matchAll(/(?:CRAFT|PORT)=(\d+)/g)].reduce((sum,m)=>sum+Number(m[1]),0);
    console.log(rule,seed,{towns:+t,large:big,piers:+p,ruins:+r});
    total += +n;
    towns += +t;
    large += big;
    piers += +p;
    ruins += +r;
  }
  doors.sort((a,b)=>a-b);
  const median = (doors[Math.floor((towns-1)/2)] + doors[Math.floor(towns/2)]) / 2;
  console.log(rule,{total,towns,large,piers,ruins,median});
  return median;
}
const old = survey('0.8.2');
const current = survey('0.9.4');
console.log('Doored building median change', ((current/old-1)*100).toFixed(1)+'%');
assert.ok(current >= old * 1.25, 'Median growth below 25%');
