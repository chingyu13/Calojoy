const { test, after } = require('node:test')
const assert = require('node:assert/strict')
const { mkdtempSync, rmSync } = require('node:fs')
const { tmpdir } = require('node:os')
const { join, resolve } = require('node:path')
const { execFileSync } = require('node:child_process')
const output = mkdtempSync(join(tmpdir(), 'calojoy-rules-'))
execFileSync(process.execPath, [resolve('node_modules/typescript/bin/tsc'), 'src/services/businessRules.ts', 'src/services/nutrition.ts', '--module', 'commonjs', '--target', 'ES2022', '--moduleResolution', 'node', '--resolveJsonModule', '--esModuleInterop', '--skipLibCheck', '--strict', '--outDir', output])
const r = require(join(output, 'services/businessRules.js'))
const n = require(join(output, 'services/nutrition.js'))
after(() => rmSync(output, {recursive:true, force:true}))
const target = {dailyIntakeKcal:2000,proteinG:100,carbsG:250,fatG:60,weeklyActivityKcal:1400,age:26,bmr:1666.67}
const now = new Date('2026-09-09T12:00:00')
const day = '2026-09-09'
const food = (patch={}) => ({id:'item',name:'Food',weightG:100,calories:2000,proteinG:100,carbsG:250,fatG:60,nutritionSource:'Manual',quantity:'100 g',...patch})
const meal = (items=[food()],patch={}) => ({id:'meal',items,eventAt:'2026-09-09T10:00:00',createdAt:'2026-09-09T10:00:00',xp:0,type:'Breakfast',time:'10:00',...patch})
const activity = (id,patch={}) => ({id,activityId:'cycling',detail1Value:30,type:'Cycling',duration:0,startTime:'10:00',eventAt:'2026-09-09T10:00:00',createdAt:`2026-09-09T10:0${id==='a'?0:1}:00`,xp:0,...patch})

test('48-hour event window accepts its boundary and rejects old, future and missing times',()=>{
 assert.equal(r.eventError(new Date(now.getTime()-48*3600000).toISOString(),now),'')
 assert.match(r.eventError(new Date(now.getTime()-48*3600000-1).toISOString(),now),/48 hours/)
 assert.match(r.eventError(new Date(now.getTime()+1).toISOString(),now),/future/)
 assert.match(r.eventError(undefined,now),/Choose/)
})
test('nutrition earns 11 XP only when all four metrics meet their own inclusive bands',()=>{
 assert.equal(r.nutritionBalance([meal()],day,target).points,11)
 assert.equal(r.nutritionBalance([meal([food({calories:1600,proteinG:80,carbsG:200,fatG:48})])],day,target).points,11)
 assert.equal(r.nutritionBalance([meal([food({calories:2200,proteinG:140,carbsG:300,fatG:72})])],day,target).points,11)
 assert.equal(r.nutritionBalance([meal([food({calories:2200.01})])],day,target).points,6)
 assert.equal(r.nutritionBalance([meal([food({calories:1440,proteinG:126,carbsG:8,fatG:100})])],day,target).points,2)
})
test('missing legacy macros never silently become complete data',()=>{
 const b=r.nutritionBalance([meal([food({proteinG:undefined,carbsG:undefined,fatG:undefined})])],day,target)
 assert.equal(b.points,5);assert.match(b.suggestion,/missing macros/)
 assert.throws(()=>r.validateFood([food({proteinG:undefined})]),/nutrition/)
 assert.throws(()=>r.validateFood([]),/at least one/)
})
test('activity references preserve fractional scoring and configured point caps',()=>{
 assert.equal(r.activityReferences.length,36)
 assert.equal(r.activityScore(activity('a',{detail1Value:1.5})),2.25)
 assert.equal(r.activityScore(activity('a',{activityId:'jogging',detail1Value:20})),20)
 assert.equal(r.activityScore(activity('a',{activityId:'swimming',detail1Value:1000})),40)
 assert.equal(r.activityScore(activity('a',{detail1Value:1,detail2Value:900})),1.5)
 assert.equal(r.activityScore({activityId:'not-defined',detail1Value:1}),0)
})
test('60 XP daily cap goes to the earliest activity and is redistributed on delete',()=>{
 const a=activity('a');const b=activity('b',{eventAt:'2026-09-09T11:00:00'})
 const original=r.activityXpForDay([b,a],day);assert.equal(original.dayTotal,60)
 assert.equal(original.points.get('a'),45);assert.equal(original.points.get('b'),15)
 const updated=r.activityXpForDay([{...a,deletedAt:now.toISOString()},b],day)
 assert.equal(updated.dayTotal,45);assert.equal(updated.points.get('b'),45);assert.equal(updated.points.has('a'),false)
 assert.equal(r.activityXpForDay([a],'2026-09-08').dayTotal,0)
})
test('duplicate activity at the same instant is rejected; editing itself is allowed',()=>{
 const a=activity('a',{eventAt:new Date(Date.now()-1000).toISOString()})
 assert.throws(()=>r.validateActivity(a,[a]),/already logged/)
 assert.doesNotThrow(()=>r.validateActivity(a,[a],'a'))
 assert.throws(()=>r.validateActivity({...a,detail1Value:0},[]),/valid distance/)
})
test('challenge progress counts consecutive active days from the start',()=>{
 const c={id:'c',startedAt:'2026-09-01',target:10,status:'ongoing',activeDates:['2026-09-01','2026-09-03']}
 assert.equal(r.challengeProgress(c),1)
 assert.equal(r.challengeProgress({...c,activeDates:['2026-09-01','2026-09-02','2026-09-03']}),3)
})
test('challenge rewards count toward lifetime XP but not weekly ranking',()=>{
 const ledger=[{id:'1',sourceType:'STREAK_CHALLENGE_BONUS',sourceLogId:null,points:15,eventDate:'2026-09-10',createdAt:'2026-09-10T12:00:00'}]
 assert.equal(r.weeklyXp(ledger,'2026-09-07'),0)
 assert.equal(r.lifetimeXp(ledger),15)
})
test('competition ties share rank and skip subsequent positions',()=>{
 assert.deepEqual(r.competitionRanks([25,25,21,20,10].map(points=>({points}))).map(m=>m.rank),[1,1,3,4,5])
})
test('nutrition XP is read from the backend NUTRITION_BONUS row for that day',()=>{
 const row=(sourceType,points,eventDate=day)=>({id:sourceType+eventDate,sourceType,sourceLogId:null,points,eventDate,createdAt:'2026-09-09T12:00:00'})
 const ledger=[row('NUTRITION_BONUS',9),row('ACTIVITY',20),row('NUTRITION_BONUS',11,'2026-09-08')]
 assert.equal(r.nutritionXp(ledger,day),9)
 assert.equal(r.nutritionXp(ledger,'2026-09-07'),0)
})
test('nutrition calculation follows profile formula and rejects undefined sex formula',()=>{
 const p={birthday:'2000-01-01',gender:'MALE',height:170,weight:70}
 const t=n.calculateTargets(p); const age=n.ageFromBirthday(p.birthday)
 assert.equal(t.dailyIntakeKcal,Math.round((10*70+6.25*170-5*age+5)*1.2))
 assert.equal(t.proteinG,56)
 assert.equal(n.calculateTargets({...p,gender:''}),null)
 assert.equal(n.calculateTargets({...p,height:251}),null)
})

test('changing only the grams rescales kcal and macros', () => {
 const item = food({ weightG: 550, calories: 385, proteinG: 22, carbsG: 44, fatG: 14 })
 const half = r.rescaleItem(item, 275)
 assert.equal(half.weightG, 275); assert.equal(half.quantity, '275 g')
 assert.equal(half.calories, 192.5); assert.equal(half.proteinG, 11); assert.equal(half.carbsG, 22); assert.equal(half.fatG, 7)
 const noWeight = r.rescaleItem(food({ weightG: undefined, calories: 100 }), 50)
 assert.equal(noWeight.calories, 100); assert.equal(noWeight.weightG, 50)
})
test('grams scale from the whole serving, rounded last (14 g fat in 550 g is 7 g in 275 g)', () => {
 const soup = food({ weightG: 550, calories: 385, proteinG: 22, carbsG: 44, fatG: 14 })
 const base = r.nutritionBase(undefined, soup)
 assert.equal(r.rescaleItem(base, 275).fatG, 7)
 // clearing the grams on the way to a new number keeps the same base
 assert.equal(r.nutritionBase(base, { ...soup, weightG: undefined }), base)
 const at275 = r.rescaleItem(base, 275)
 assert.equal(r.nutritionBase(base, at275), base)
 assert.equal(r.rescaleItem(r.nutritionBase(base, at275), 550).fatG, 14)
})
test('a re-estimate or a typed kcal becomes the new base', () => {
 const old = food({ weightG: 550, calories: 385, proteinG: 22, carbsG: 44, fatG: 14 })
 const reestimated = { ...old, weightG: 500, calories: 1000, proteinG: 40, carbsG: 120, fatG: 40 }
 const base = r.nutritionBase(old, reestimated)
 assert.equal(base, reestimated)
 assert.equal(r.rescaleItem(base, 250).calories, 500)
 const typed = { ...old, calories: 300 }
 assert.equal(r.rescaleItem(r.nutritionBase(old, typed), 275).calories, 150)
})
test('a confirmed 0 kcal item is not treated as missing', () => {
 assert.equal(r.needsNutrition(food({ calories: 0, proteinG: 0, carbsG: 0, fatG: 0, name: 'Water' })), false)
 assert.equal(r.needsNutrition({ id: 'x', name: '', quantity: '', calories: 0, nutritionSource: 'Manual' }), true)
 assert.equal(r.needsNutrition(food({ calories: 52 })), false)
})
