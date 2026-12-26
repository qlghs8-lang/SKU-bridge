import {createRoot} from 'react-dom/client'
import {useState,useEffect} from 'react'
import {Button,CssBaseline,ThemeProvider,createTheme} from '@mui/material'
import {get,date,Grid,Tag,useTask} from './shared'
import {Imports,Products,Exceptions,Audit} from './operations'
import './style.css'

const theme = createTheme({
  palette:{primary:{main:'#08796b'},background:{default:'#f4f6f9'},text:{primary:'#192b40'}},
  typography:{fontFamily:'Arial, "Malgun Gothic", sans-serif',button:{textTransform:'none',fontWeight:700}},
  shape:{borderRadius:8},
  components:{MuiButton:{defaultProps:{variant:'contained',disableElevation:true}}}
})
const pages = [
  ['대시보드',Dashboard,'M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z'],
  ['연동 검증·적용',Imports,'M3 7h18l-4-4 M21 17H3l4 4'],
  ['상품 식별',Products,'M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0 M15 15l6 6'],
  ['예외 관리',Exceptions,'M12 3L2 21h20z M12 10v4 M12 17v.3'],
  ['감사 로그',Audit,'M5 3h14v18H5z M9 8h6 M9 12h6 M9 16h4']
]
function App(){
  const [index,select] = useState(0)
  const [title,Page] = pages[index]
  return <ThemeProvider theme={theme}><CssBaseline/>
    <aside><strong><b>SKU</b> SKU-bridge</strong>
      <nav>{pages.map(([label,,path],i)=><button key={label} aria-current={index===i?'page':undefined} onClick={()=>select(i)}>
        <svg viewBox="0 0 24 24"><path d={path}/></svg>{label}</button>)}</nav>
      <footer>로컬 시연 환경 · Mock</footer>
    </aside>
    <main><header><h1>{title}</h1><small>SKU-bridge &nbsp; / &nbsp; 상품 연동 관리</small></header>
      <Page/>
    </main>
  </ThemeProvider>
}

function Dashboard(){
  const [data,set] = useState()
  const {run,busy,feedback} = useTask()
  const refresh = ()=>run(async()=>set(await get('dashboard')))
  useEffect(()=>{ refresh() },[])
  return <>
    <div className="bar"><h2>최초 적용 현황</h2><Button variant="outlined" disabled={busy} onClick={refresh}>↻ 새로고침</Button></div>
    {feedback}
    {data && <>
      <div className="tiles">{[
        ['자동 매핑률',data.autoMappingRate.toLocaleString('ko',{maximumFractionDigits:2})+'%','자동 매핑 행 ÷ 전체 적용 행'],
        ['적용 작업',data.appliedJobs,'적용을 마친 작업 수'],
        ['전체 적용 행',data.appliedRows,'건너뛴 행(SKIP) 포함'],
        ['자동 매핑 행',data.autoMappedRows,'새 코드를 부여한 행'],
        ['변경 없음',data.unchangedRows,'기존 값과 동일한 행']
      ].map(([label,value,info])=><section key={label}>{label}<strong>{value}</strong><small>{info}</small></section>)}</div>
      <div className="split">
        <section><h2>현재 등록 상태</h2>
          {[[ '등록 SKU','전체 상품 옵션',data.totalSkus],['미해결 예외','검토 대기 중인 건',data.openExceptions],
            ['해결된 예외','재처리를 마친 건',data.resolvedExceptions]].map(([label,desc,n])=>
            <div className="stat" key={label}>{label}<small>{desc}</small><b>{n}</b></div>)}
        </section>
        <section><h2>미해결 예외 원인</h2>
          {data.exceptionByError.map(({errorCode,count})=><div key={errorCode} className="cause">
            <div className="bar">{errorCode}<b>{count}건</b></div>
            <div><i style={{width:100*count/data.openExceptions+'%'}}/></div></div>)}
          {!data.exceptionByError.length && <p className="empty">미해결 예외가 없습니다.</p>}
        </section>
      </div>
      <section><h2>최근 작업 <small>검증 포함 · 최신 5건</small></h2>
        <Grid heads={['작업 번호','판매처','상태','검증 일시 (KST)','적용 일시 (KST)']}
          rows={data.recentJobs.map(j=>['#'+j.jobId,j.storeCode,<Tag value={j.status}/>,date(j.createdAt),date(j.appliedAt)])}/>
      </section>
    </>}
  </>
}
createRoot(document.getElementById('root')).render(<App/>)

