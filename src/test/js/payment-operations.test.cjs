const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const script = fs.readFileSync('src/main/resources/static/script.js', 'utf8');
const locationCode = script.slice(script.indexOf('function paymentOperationsLocation('), script.indexOf('function initLoginPage()'));
const incidentCode = script.slice(script.indexOf('function incidentRequestId('), script.indexOf('async function requestAuth('));
function parse(search) {
  const context = {URLSearchParams, window:{location:{search}}}; vm.createContext(context);
  vm.runInContext(locationCode, context);
  return context.paymentOperationsLoginReturnUrl();
}
test('login return accepts only the fixed page and validated query', () => {
  assert.equal(parse('?return=payment-operations&type=APPROVAL&id=1&target=https://evil.test'), 'payment-operations.html?page=0&size=20&type=APPROVAL&id=1');
  assert.equal(parse('?return=payment-operations&kind=CANCELLATION&retryState=DUE'), 'payment-operations.html?kind=CANCELLATION&retryState=DUE&page=0&size=20');
  for (const query of ['type=OTHER&id=1', 'type=APPROVAL&id=0', 'type=APPROVAL&id=9223372036854775808', 'size=101', 'page=-1', 'kind=UNKNOWN', 'retryState=UNKNOWN']) {
    assert.equal(parse('?return=payment-operations&'+query), null);
  }
});
class Element {
  constructor(tag = 'div', text = '') { this.tagName=tag; this.textContent=text; this.children=[]; this.events={}; this.hidden=false; this.disabled=false; this.style={}; }
  append(node) {this.children.push(node);}
  replaceChildren() {this.children=[];}
  addEventListener(name, fn) {this.events[name]=fn;}
  setAttribute() {}
  all() {return [this, ...this.children.flatMap(node => node.all())];}
}
const row = {type:'APPROVAL', id:1, kind:'VERIFY_APPROVAL', status:'PENDING', amount:1000, retryCount:0, orderId:'test', canReconcile:true};
function harness(request, locationSearch = '?type=APPROVAL&id=1') {
  const nodes = Object.fromEntries(['operations-search','operations-message','operations-content','operations-retry','operations-login',
    'operations-overview','operations-retry-groups','operations-checked-at'].map(id=>[id,new Element()]));
  const search=nodes['operations-search']; search.elements={kind:{value:''},orderId:{value:''},retryState:{value:''}};
  const main=new Element(); Object.values(nodes).forEach(node=>main.append(node));
  const document={getElementById:id=>nodes[id],createElement:tag=>new Element(tag),querySelector:()=>main,querySelectorAll:()=>main.all().filter(node=>['button','input','select','a'].includes(node.tagName))};
  const ctx={URLSearchParams,AbortController,document,requestAuth:request,readJson:response=>response.json(),history:{replaceState(){}},location:{search:locationSearch},window:{confirm:()=>true,addEventListener(){},location:{search:''}}};
  vm.createContext(ctx); vm.runInContext(locationCode,ctx);
  vm.runInContext(incidentCode,ctx);
  vm.runInContext(fs.readFileSync('src/main/resources/static/payment-operations.js','utf8'),ctx);
  return {nodes,main};
}
const response=data=>({ok:true,status:200,json:async()=>({data})});
const tick=()=>new Promise(resolve=>setImmediate(resolve));

test('요약 건수를 선택하면 주문 검색을 초기화하고 해당 복구 시각의 목록을 조회한다', async () => {
  const requests = [];
  const {nodes, main} = harness(async url => {
    requests.push(url);
    return response({checkedAt:'2026-12-05T02:00:00',
      groups:[{kind:'VERIFY_APPROVAL',due:2,scheduled:1,unscheduled:0,oldestDelaySeconds:91}],
      page:{items: requests.length === 1 ? [] : [row], page:0, totalElements: requests.length === 1 ? 0 : 2}});
  }, '?page=2&orderId=fixture');
  await tick();
  assert.match(requests[0], /\/overview\?orderId=fixture&page=2/);
  assert.equal(nodes['operations-overview'].hidden, false);
  assert.equal(nodes['operations-retry-groups'].all().some(node => node.textContent === '1분 31초'), true);
  await main.all().find(node => node.tagName === 'button' && node.textContent === '2건').events.click();
  await tick();
  assert.match(requests[1], /kind=VERIFY_APPROVAL&retryState=DUE&page=0/);
  assert.doesNotMatch(requests[1], /orderId/);
  assert.equal(nodes['operations-search'].elements.retryState.value, 'DUE');
  assert.equal(nodes['operations-content'].all().some(node => node.textContent === '검색 결과 2건'), true);
});

test('빈 현황은 0건으로 표시하고 접근 실패 후에는 이전 현황을 지운다', async () => {
  let denied = false;
  const {nodes} = harness(async () => denied ? {ok:false,status:403,json:async()=>({})}
    : response({checkedAt:'2026-12-05T02:00:00',
      groups:[{kind:'CANCELLATION',due:0,scheduled:0,unscheduled:0,oldestDelaySeconds:null}],
      page:{items:[],page:0,totalElements:0}}), '');
  await tick();
  assert.equal(nodes['operations-overview'].hidden, false);
  assert.match(nodes['operations-message'].textContent, /미확정 거래가 없습니다/);
  denied = true;
  await nodes['operations-retry'].events.click();
  assert.equal(nodes['operations-overview'].hidden, true);
  assert.equal(nodes['operations-retry-groups'].children.length, 0);
  assert.match(nodes['operations-message'].textContent, /관리자 권한이 필요/);
});

test('lost POST response performs a GET and never repeats the action', async()=>{
  let posts=0, gets=0;
  const {main,nodes}=harness(async(url,options)=>{
    if(options.method==='POST') {posts++; throw new Error('response lost');}
    gets++; return response(gets===1 ? row : {...row,status:'SUCCESS',pending:false,canReconcile:false});
  });
  await tick();
  await main.all().find(node=>node.textContent==='개별 복구').events.click();
  assert.equal(posts,1); assert.equal(gets,2);
  assert.match(nodes['operations-message'].textContent,/응답을 확인하지 못했습니다/);
  assert.equal(main.all().find(node=>node.textContent==='개별 복구').disabled,true);
});
test('concurrent clicks submit once and navigation is locked during recovery', async()=>{
  let release, posts=0;
  const {main,nodes}=harness(async(url,options)=>{
    if(options.method==='POST'){posts++; await new Promise(resolve=>release=resolve);}
    return response(row);
  });
  await tick();
  const action=main.all().find(node=>node.textContent==='개별 복구');
  const pending=action.events.click(); await tick();
  assert.equal(action.disabled,true);
  await action.events.click();
  nodes['operations-search'].events.submit({preventDefault(){}});
  assert.equal(posts,1); release(); await pending;
});
test('CSRF failure is explained and the POST is not automatically retried',async()=>{
  let posts=0;
  const {main,nodes}=harness(async(url,options)=>{
    if(options.method==='POST'){posts++; const e=new Error();e.code='CSRF_INVALID';throw e;}
    return response(row);
  });
  await tick(); await main.all().find(node=>node.textContent==='개별 복구').events.click();
  assert.equal(posts,1);assert.match(nodes['operations-message'].textContent,/보안 토큰/);
});

test('reconcile shows only a valid request ID for the affected action', async () => {
  const id = 'aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee';
  for (const value of [id, 'sensitive-<raw-header>', undefined]) {
    let posts = 0;
    const {main, nodes} = harness(async (url, options) => {
      if (options.method === 'POST') {
        posts++;
        return {ok:false, status:503, headers:{get:() => value}, json:async () => ({code:'PAYMENT_11'})};
      }
      return response(row);
    });
    await tick();
    await main.all().find(node => node.textContent === '개별 복구').events.click();
    const message = nodes['operations-message'].textContent;
    assert.equal(message.includes(id), value === id);
    assert.doesNotMatch(message, /raw-header/);
    assert.equal(posts, 1);
    await nodes['operations-retry'].events.click();
    assert.doesNotMatch(nodes['operations-message'].textContent, /요청 번호/);
  }
});
