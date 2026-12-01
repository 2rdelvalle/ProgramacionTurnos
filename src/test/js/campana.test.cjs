const {test}=require('node:test');const assert=require('node:assert/strict');const fs=require('node:fs');const vm=require('node:vm');
test('el layout carga campana y avisos fuera de comentarios HTML',()=>{
 const html=fs.readFileSync('src/main/resources/templates/fragments/layout.html','utf8').replace(/<!--[\s\S]*?-->/g,'');
 assert.match(html,/<script[^>]+seguimiento\.js[^>]*><\/script>/);
 assert.match(html,/<script[^>]+avisos-procesos\.js[^>]*><\/script>/);
});
