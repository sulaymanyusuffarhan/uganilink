import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync, existsSync} from 'node:fs';

const read = file => readFileSync(file, 'utf8');
const png = file => {
  const data = readFileSync(file);
  assert.deepEqual([...data.subarray(0,8)], [137,80,78,71,13,10,26,10], `${file} is a PNG`);
  assert.ok(data.readUInt32BE(16) > 0 && data.readUInt32BE(20) > 0);
};

test('Zana branding and payment marks are present on both platforms', () => {
  const page = read('src/main.jsx'), payments = read('src/payments.jsx');
  assert.match(read('index.html'), /<title>Zana/);
  assert.match(page, /images\/brand\/zana-logo\.png/);
  assert.match(page, /Zana means tools, equipment or resources/);
  assert.match(payments, /Availability depends on DPO and the merchant account/);
  const brand = read('android/app/src/main/java/tz/uganilink/app/NativeBrand.kt');
  for (const name of ['halopesa','mpesa','airtel_money','yas']) {
    png(`public/images/brand/${name}.png`);
    png(`android/app/src/main/res/drawable-nodpi/${name}.png`);
    assert.ok(payments.includes(`'${name}'`));
    assert.ok(brand.includes(`R.drawable.${name}`));
  }
  png('public/images/brand/zana-logo.png');
  png('public/images/brand/favicon.png');
  png('android/app/src/main/res/drawable-nodpi/zana_logo.png');
  png('android/app/src/main/res/drawable-nodpi/ic_launcher.png');
  assert.ok(!existsSync('android/app/src/main/res/drawable/ic_launcher.xml'));
  assert.match(read('android/app/src/main/res/values/strings.xml'), /name="app_name">Zana</);
  assert.match(read('android/app/src/main/res/values-sw/strings.xml'), /name="app_name">Zana</);
});
