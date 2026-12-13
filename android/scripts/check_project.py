#!/usr/bin/env python3
"""Lightweight static checks; does not replace an Android/Gradle build or device tests."""
from pathlib import Path
from xml.etree import ElementTree as ET
import re

root = Path(__file__).resolve().parents[1]
res = root / 'app/src/main/res'
android_ns = '{http://schemas.android.com/apk/res/android}'
manifest = ET.parse(root / 'app/src/main/AndroidManifest.xml').getroot()
app = manifest.find('application')
assert app is not None and app.get(android_ns + 'usesCleartextTraffic') == 'false'
assert app.get(android_ns + 'allowBackup') == 'false'
assert {p.get(android_ns + 'name') for p in manifest.findall('uses-permission')} == {'android.permission.INTERNET'}
assert app.find('activity').get(android_ns + 'exported') == 'true'

languages = {}
for lang in ('values', 'values-sw'):
    tree = ET.parse(res / lang / 'strings.xml')
    items = tree.findall('string')
    mapping = {item.get('name'): ''.join(item.itertext()) for item in items}
    assert len(mapping) == len(items), f'duplicate strings in {lang}'
    languages[lang] = mapping
assert languages['values'].keys() == languages['values-sw'].keys(), 'missing localized strings'
for key in languages['values']:
    placeholders = lambda text: sorted(re.findall(r'%\d+\$[a-z]', text))
    assert placeholders(languages['values'][key]) == placeholders(languages['values-sw'][key]), key
for xml in root.rglob('*.xml'):
    ET.parse(xml)
sources = list((root / 'app/src/main/java').rglob('*.kt'))
source = "\n".join(p.read_text() for p in sources)
assert 'android.webkit' not in source and 'WebView' not in source, 'web rendering is not allowed'
for route in ('/api/login', '/api/register', '/api/dashboard', '/api/lms/courses', '/api/experts', '/api/content', '/api/payments/orders'):
    assert route in source, f'missing native API route: {route}'
print('Android manifest, resource parity, XML, native-only and API route checks passed. A Gradle build and device tests are still required.')
