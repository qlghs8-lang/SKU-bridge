import {useEffect,useState,useRef} from 'react'
import {Button,Alert,Dialog,DialogTitle,DialogContent,TextField} from '@mui/material'
import {api,get,json,date,Grid,Listing,Field,Tag,useTask} from './shared'

function Detail({title,close,busy,children}) {
  return <Dialog fullWidth maxWidth="md" open onClose={busy?undefined:close}>
    <DialogTitle className="bar">{title}<Button variant="text" disabled={busy} onClick={close}>닫기</Button></DialogTitle>
    <DialogContent>{children}</DialogContent>
  </Dialog>
}
function parse(text) {
  try {return JSON.parse(text)} catch {throw Error('JSON 형식을 확인하세요.')}
}
export function Imports(){
  const [stores,setStores] = useState([])
  const [input,setInput] = useState('')
  const [job,setJob] = useState()
  const [revision,refresh] = useState(0)
  const {run,busy,feedback} = useTask()
  useEffect(()=>{ run(async()=>setStores((await get('mock/stores')).items)) },[])
  function change(value) {setInput(value); setJob(null)}
  function process(apply) {
    run(async()=>{
      if(!apply) setJob(null)
      const result = apply ? await api('imports/'+job.jobId+'/apply') : await api('imports/validate',parse(input))
      setJob(result)
      refresh(n=>n+1)
    })
  }
  return <>
    <section>
      <div className="bar"><h2>상품 입력</h2>{stores.map(s=>
        <Button key={s.code} disabled={busy} variant="outlined" onClick={()=>run(async()=>
          change(json(await get('mock/stores/'+s.code+'/products'))))}>{s.name} 불러오기</Button>)}</div>
      <TextField multiline rows={6} fullWidth disabled={busy} placeholder="판매처를 선택하거나 상품 JSON을 입력하세요."
        value={input} onChange={e=>change(e.target.value)}/>
      <div className="bar"><small>검증 단계에서는 SKU와 매핑이 변경되지 않습니다.</small>
        <Button disabled={busy||!input.trim()} onClick={()=>process(false)}>사전 검증</Button></div>
    </section>
    {feedback}
    {job && <section>
      <div className="bar"><h2>작업 #{job.jobId} <Tag value={job.status}/></h2>
        {job.status==='PREVIEWED' ? <Button disabled={busy} onClick={()=>process(true)}>검증 결과 적용</Button> : date(job.appliedAt)+' KST'}</div>
      <p>{Object.entries(job.counts).map(([key,n])=>key+' '+n).join('  ·  ')}</p>
      <Grid heads={['행','원본 코드','검증','제안 코드','판단 근거','적용','적용 코드','SKU','예외']}
        rows={job.rows.map(r=>[r.rowNo,r.sourceSkuCode||'—',<Tag value={r.action}/>,r.proposedTargetCode,
          [r.errorCode,r.message].filter(Boolean).join(' · '),r.appliedAction,r.appliedTargetCode,r.skuId,r.exceptionId])}/>
    </section>}
    <Listing path="imports" title="작업 이력" revision={revision}
      fields={[['status','상태',['','PREVIEWED','APPLIED']],['storeCode','판매처']]}
      heads={['작업 번호','판매처','상태','검증 일시 (KST)']}
      row={j=>[<Button variant="text" disabled={busy} onClick={()=>run(async()=>{
        change(''); setJob(await get('imports/'+j.jobId))
      })}>#{j.jobId}</Button>,j.storeCode,<Tag value={j.status}/>,date(j.createdAt)]}/>
  </>
}

export function Products(){
  const [result,setResult] = useState()
  const [sku,setSku] = useState()
  const {run,busy,feedback} = useTask()
  function search(event) {
    event.preventDefault()
    const params = new URLSearchParams(new FormData(event.currentTarget))
    if(!params.get('storeCode')) params.delete('storeCode')
    setResult(null)
    run(async()=>setResult(await get('products/search?'+params)))
  }
  function add(event) {
    event.preventDefault()
    const form = event.currentTarget
    run(async()=>{
      const updated = await api('skus/'+sku.skuId+'/identifiers',Object.fromEntries(new FormData(form)))
      setSku(updated)
      setResult({...result,items:result.items.map(x=>x.skuId===updated.skuId?updated:x)})
      form.reset()
    })
  }
  return <section><h2>식별자 정확 일치 검색</h2>
    <form onSubmit={search}>
      <Field name="type" label="유형" defaultValue="ANY" options={['ANY','SOURCE','TARGET','INTERNAL','BARCODE']}/>
      <Field name="query" label="상품 코드 또는 바코드" required/>
      <Field name="storeCode" label="판매처 (선택)"/>
      <Button type="submit" disabled={busy}>검색</Button>
    </form>
    {!sku && feedback}
    {result && <>
      <p>{result.matchStatus} · {result.items.length}개 후보 {result.truncated && ' · 판매처로 범위를 좁혀 주세요.'}</p>
      <Grid heads={['상품명','판매처','옵션','원본 코드','연동 코드','바코드']}
        rows={result.items.map(x=>[<Button variant="text" disabled={busy} onClick={()=>run(async()=>setSku(await get('skus/'+x.skuId)))}>{x.name}</Button>,
          x.storeCode,x.color+' / '+x.size,x.sourceSkuCode,x.targetCode,x.barcodes.join(', ')||'—'])}/>
    </>}
    {sku && <Detail title={sku.name+' · '+sku.internalSkuCode} close={()=>setSku(null)} busy={busy}>
      <p>판매처 {sku.storeCode} · 상품 {sku.externalProductId} · 옵션 {sku.externalOptionId} ({sku.color} / {sku.size})</p>
      <p>원본 {sku.sourceSkuCode} → 연동 {sku.targetCode}</p>
      <p>바코드 {sku.barcodes.join(', ')||'없음'}</p>
      <form onSubmit={add}><Field name="barcode" label="새 바코드" required/><Field name="reason" label="등록 사유" required/>
        <Button type="submit" disabled={busy}>바코드 추가</Button></form>{feedback}
    </Detail>}
  </section>
}

export function Exceptions(){
  const [item,setItem] = useState()
  const [draft,setDraft] = useState('')
  const [reason,setReason] = useState('')
  const [outcome,setOutcome] = useState()
  const [revision,refresh] = useState(0)
  const key = useRef(null)
  const {run,busy,feedback} = useTask()
  const path = 'exceptions/'+item?.id
  const editable = item?.status==='OPEN'
  function show(data){
    setItem(data)
    setDraft(json(data.workingPayload))
    setReason('')
    key.current = null
  }
  function save(){
    run(async()=>{
      setOutcome(null)
      show(await api(path,{workingPayload:parse(draft),version:item.version,reason},'PATCH'))
      refresh(n=>n+1)
    })
  }
  function retry(){
    run(async()=>{
      key.current ??= crypto.randomUUID()
      const result = await api(path+'/retry',{version:item.version,requestId:key.current})
      setOutcome(result)
      refresh(n=>n+1)
      show(await get(path))
    })
  }
  return <>
    {!item && feedback}
    <Listing path="exceptions" title="검토 내역" revision={revision}
      fields={[['status','상태',['','OPEN','RESOLVED']],['errorCode','오류 코드']]}
      heads={['예외 번호','판매처','상품명','최근 오류','상태','시도','생성 일시 (KST)']}
      row={x=>[<Button variant="text" disabled={busy} onClick={()=>run(async()=>{
        setOutcome(null); show(await get('exceptions/'+x.id))
      })}>#{x.id}</Button>,x.storeCode,String(x.originalPayload.name??'—'),x.errorCode,<Tag value={x.status}/>,x.attemptCount,date(x.createdAt)]}/>
    {item && <Detail title={'예외 #'+item.id+' · 판매처 '+item.storeCode} busy={busy} close={()=>setItem(null)}>
      <Tag value={item.status}/> {item.errorCode} · 시도 {item.attemptCount}회 · 버전 {item.version}
      <p>최근 수정 사유 &nbsp; {item.latestReason || '—'}</p>
      <div className="split">
        <div><h3>원본</h3><pre>{json(item.originalPayload)}</pre></div>
        <div><h3>작업 데이터</h3><TextField fullWidth multiline minRows={10} disabled={busy||!editable}
          value={draft} onChange={e=>setDraft(e.target.value)}/></div>
      </div>
      {editable && <div className="bar">
        <TextField size="small" label="수정 사유" disabled={busy} value={reason} onChange={e=>setReason(e.target.value)}/>
        <Button disabled={busy||!reason.trim()} variant="outlined" onClick={save}>수정 저장</Button>
        <Button disabled={busy||draft!==json(item.workingPayload)||!!reason} onClick={retry}>저장된 값 재처리</Button>
      </div>}
      {feedback}
      {outcome && <Alert severity={outcome.status==='OPEN'?'warning':'success'}>
        {[outcome.status,outcome.action,outcome.errorCode].filter(Boolean).join(' · ')}</Alert>}
    </Detail>}
  </>
}

export function Audit(){
  const [log,setLog] = useState()
  return <>
    <Listing path="audit-logs" title="작업 기록" fields={[
      ['action','작업',['','PREVIEW','APPLY_JOB','APPLY_ROW','ADD_BARCODE','EDIT_EXCEPTION','RETRY_EXCEPTION']],
      ['targetType','대상',['','IMPORT_JOB','IMPORT_ROW','SKU','EXCEPTION']],
      ['correlationId','연관 ID'],['from','시작 KST (포함)'],['to','종료 KST (제외)']]}
      heads={['번호','일시 (KST)','작업','대상','작업자','연관 ID']}
      row={x=>[<Button variant="text" onClick={()=>setLog(x)}>#{x.id}</Button>,date(x.occurredAt),x.action,
        x.targetType+' #'+x.targetId,x.actor,x.correlationId]}/>
    {log && <Detail title={'기록 #'+log.id+' · '+log.action} close={()=>setLog(null)}>
      <p>{date(log.occurredAt)} KST · {log.actor} · {log.targetType} #{log.targetId}</p>
      <p>연관 ID {log.correlationId}</p><p>사유 {log.reason||'—'}</p>
      <div className="split">{[['변경 전',log.before],['변경 후',log.after]].map(([label,value])=>
        <div key={label}><h3>{label}</h3><pre>{json(value)}</pre></div>)}</div>
    </Detail>}
  </>
}

