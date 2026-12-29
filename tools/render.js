// Rasterises art/kit/*.svg into res/drawable-*. usage: node render.js (needs @resvg/resvg-js on NODE_PATH)
const {Resvg}=require('@resvg/resvg-js'),fs=require('fs'),p=require('path');
const root=p.dirname(__dirname),dens={mdpi:1,hdpi:1.5,xhdpi:2,xxhdpi:3};
const png=(f,w)=>new Resvg(fs.readFileSync(p.join(root,'art/kit',f+'.svg'),'utf8'),{fitTo:{mode:'width',value:Math.round(w)}}).render().asPng();
const art={kit_peek:140,kit_sit:140,kit_heart:200,kit_private:130,kit_meditate:180};
for(const [d,k] of Object.entries(dens)){const o=p.join(root,'app/res','drawable-'+d);fs.mkdirSync(o,{recursive:true});
  fs.writeFileSync(p.join(o,'ic_launcher.png'),png('icon',48*k)); for(const [n,w] of Object.entries(art)) fs.writeFileSync(p.join(o,n+'.png'),png(n,w*k));}
fs.mkdirSync(p.join(root,'app/res/drawable-xxxhdpi'),{recursive:true}); fs.writeFileSync(p.join(root,'app/res/drawable-xxxhdpi/ic_launcher.png'),png('icon',192));
fs.mkdirSync(p.join(root,'app/assets'),{recursive:true}); fs.writeFileSync(p.join(root,'app/assets/kit_plug.png'),png('kit_plug',320));
