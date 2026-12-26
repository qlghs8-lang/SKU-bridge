import {useState, useEffect, useRef} from 'react'
import {Alert, Button, LinearProgress, TextField, MenuItem} from '@mui/material'

export const json = value => JSON.stringify(value,null,2)
const seoul = new Intl.DateTimeFormat('sv-SE', {timeZone:'Asia/Seoul', dateStyle:'short', timeStyle:'medium'})
export const date = value => value ? seoul.format(new Date(value)) : '—'
export async function api(path, body, method='POST') {
  const response = await fetch('/api/'+path, method === 'GET' ? {} : {
    method, headers:{'Content-Type':'application/json'}, body:JSON.stringify(body)
  })
  const data = await response.json()
  if (!response.ok) throw Error([data.code || response.status,data.message].join(' · '))
  return data
}
export const get = path => api(path,undefined,'GET')
export function useTask() {
  const lock = useRef(false)
  const [busy,setBusy] = useState(false)
  const [error,setError] = useState('')
  async function run(fn) {
    if (lock.current) return
    lock.current = true
    setBusy(true)
    setError('')
    try { await fn() } catch(e) { setError(e.message) }
    finally { lock.current = false; setBusy(false) }
  }
  return {run,busy,feedback:<>{busy && <LinearProgress/>}{error && <Alert severity="error">{error}</Alert>}</>}
}
export function Field({label,options,...props}) {
  return <TextField size="small" label={label} select={!!options} {...props}>
    {options?.map(x=><MenuItem key={x} value={x}>{x || '전체'}</MenuItem>)}
  </TextField>
}
export function Tag({value}) {
  return <span className={'tag '+value}>{value}</span>
}
export function Grid({heads,rows}) {
  return <div className="scroll"><table><thead><tr>{heads.map(h=><th key={h}>{h}</th>)}</tr></thead>
    <tbody>{rows.map((cells,i)=><tr key={i}>{cells.map((v,j)=><td key={j}>{v ?? '—'}</td>)}</tr>)}</tbody>
  </table>{!rows.length && <p className="empty">표시할 내역이 없습니다.</p>}</div>
}
export function Listing({path,title,fields,heads,row,revision=0}) {
  const {run,busy,feedback} = useTask()
  const [data,setData] = useState()
  const [filters,setFilters] = useState({})
  function load(page,query=filters) {
    run(async()=>{
      setData(undefined)
      setData(await get(path+'?'+new URLSearchParams({...query,page})))
    })
  }
  useEffect(()=>{ load(0) },[revision])
  function submit(event) {
    event.preventDefault()
    const query = {}
    for (const [key,value] of new FormData(event.currentTarget)) {
      if(value.trim()) query[key] = ['from','to'].includes(key) ? new Date(value+'+09:00').toISOString() : value.trim()
    }
    setFilters(query)
    load(0,query)
  }
  return <section><h2>{title}</h2>
    <form onSubmit={submit}>{fields.map(([name,label,options])=>
      <Field key={name} name={name} label={label} options={options} defaultValue=""
        {...(['from','to'].includes(name) && {type:'datetime-local',slotProps:{inputLabel:{shrink:true}}})}/>)}
      <Button disabled={busy} type="submit">조회</Button></form>
    {feedback}
    {data && <><Grid heads={heads} rows={data.items.map(row)}/>
      <div className="bar">총 {data.total}건
        <Button variant="text" disabled={!data.page} onClick={()=>load(data.page-1)}>이전</Button>
        {data.page+1}
        <Button variant="text" disabled={(data.page+1)*data.size>=data.total} onClick={()=>load(data.page+1)}>다음</Button>
      </div></>}
  </section>
}

