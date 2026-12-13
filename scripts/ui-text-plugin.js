import crypto from 'node:crypto';

// Legacy content-based keys remain fallbacks so existing published overrides survive.
// Occurrence keys let an administrator change one instance without changing others.
export function keyFor(text,prefix='ui'){return prefix+'.'+crypto.createHash('sha256').update(text).digest('hex').slice(0,16)}
function clean(value){
 const lines=value.replace(/\t/g,' ').split(/\r\n|\n|\r/);let last=0;lines.forEach((l,i)=>{if(/[^ ]/.test(l))last=i});
 return lines.map((line,i)=>{let s=line;if(i!==0)s=s.replace(/^ +/,'');if(i!==lines.length-1)s=s.replace(/ +$/,'');return s+(i!==last&&s?' ':'')}).join('');
}
export default function uiTextPlugin({types:t},options={}){
 const record=options.record||(()=>{}), occurrences=new Map();
 function occurrence(path,kind,original,sw=''){
  const filename=(path.hub.file.opts.filename||'unknown').replace(/\\/g,'/').split('/src/').pop();
  const loc=path.node.loc?.start||{line:0,column:0};
  const location=`${filename}:${loc.line}:${loc.column}`;
  const legacy=keyFor(original,kind==='link'?'link':'ui');
  const identity=`${filename}:${kind}:${original}`,index=occurrences.get(identity)||0;occurrences.set(identity,index+1);
  const key=keyFor(`${identity}:${index}`,kind==='link'?'linkel':'element');
  record(legacy,original,sw,kind==='link'?'link':undefined);
  record(key,original,sw,kind==='link'?'element-link':'element-text',location);
  return {key,legacy};
 }
 function expression(raw,path){let value=clean(raw);if(!value.trim()||!/[A-Za-z]/.test(value))return null;let prefix=value.match(/^\s*/)[0],suffix=value.match(/\s*$/)[0],content=value.trim(),{key,legacy}=occurrence(path,'text',content);let call=t.callExpression(t.identifier('__uiText'),[t.stringLiteral(key),t.stringLiteral(content),t.stringLiteral(''),t.stringLiteral(legacy)]);if(prefix)call=t.binaryExpression('+',t.stringLiteral(prefix),call);if(suffix)call=t.binaryExpression('+',call,t.stringLiteral(suffix));return call;}
 return {visitor:{
  CallExpression(path){const n=path.node;if(!t.isIdentifier(n.callee,{name:'tr'})||n.arguments.length!==3||!t.isIdentifier(n.arguments[0],{name:'lang'})||!t.isStringLiteral(n.arguments[1])||!t.isStringLiteral(n.arguments[2]))return;const en=n.arguments[1].value,sw=n.arguments[2].value,{key,legacy}=occurrence(path,'text',en,sw);path.replaceWith(t.callExpression(t.identifier('__uiText'),[t.stringLiteral(key),t.stringLiteral(en),t.stringLiteral(sw),t.stringLiteral(legacy)]));this.needsImport=true;},
  JSXElement(path){const node=path.node,opening=node.openingElement;if(t.isJSXIdentifier(opening.name,{name:'option'})&&!opening.attributes.some(a=>t.isJSXAttribute(a)&&t.isJSXIdentifier(a.name,{name:'value'}))&&node.children.length===1&&t.isJSXText(node.children[0])){const val=clean(node.children[0].value).trim();if(val)opening.attributes.push(t.jsxAttribute(t.jsxIdentifier('value'),t.stringLiteral(val)));}},
  JSXText(path){const e=expression(path.node.value,path);if(e){path.replaceWith(t.jsxExpressionContainer(e));this.needsImport=true;}},
  JSXExpressionContainer(path){
    const parent=path.parentPath;if(parent.isJSXAttribute()&&(!t.isJSXIdentifier(parent.node.name)||!['alt','placeholder','title','label','text','aria-label'].includes(parent.node.name.name)))return;
    const replace=(node)=>{if(t.isStringLiteral(node)){const e=expression(node.value,path);if(e){this.needsImport=true;return e}return node}if(t.isConditionalExpression(node)){node.consequent=replace(node.consequent);node.alternate=replace(node.alternate)}else if(t.isLogicalExpression(node)){node.right=replace(node.right)}return node;};
    path.node.expression=replace(path.node.expression);
  },
  JSXAttribute(path){const a=path.node;if(!t.isJSXIdentifier(a.name)||!t.isStringLiteral(a.value))return;if(['to','href'].includes(a.name.name)&&a.value.value.startsWith('/')&&!a.value.value.startsWith('//')&&!a.value.value.startsWith('/api/')){const original=a.value.value,{key,legacy}=occurrence(path,'link',original);a.value=t.jsxExpressionContainer(t.callExpression(t.identifier('__uiLink'),[t.stringLiteral(key),t.stringLiteral(original),t.stringLiteral(legacy)]));this.needsImport=true;this.needsLink=true;return;}if(!['alt','placeholder','title','label','text','aria-label'].includes(a.name.name))return;const e=expression(a.value.value,path);if(e){a.value=t.jsxExpressionContainer(e);this.needsImport=true;}},
  Program:{exit(path){if(this.needsImport&&!options.collectOnly)path.unshiftContainer('body',t.importDeclaration([t.importSpecifier(t.identifier('__uiText'),t.identifier('uiText')),...(this.needsLink?[t.importSpecifier(t.identifier('__uiLink'),t.identifier('uiLink'))]:[])],t.stringLiteral('./ui-text.js')))}}
 }};
}
