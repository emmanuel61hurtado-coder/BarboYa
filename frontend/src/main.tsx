import React from 'react'
import ReactDOM from 'react-dom/client'
import PlatformApp from './routes/PlatformApp'
import './fonts'
import './index.css'

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <PlatformApp />
  </React.StrictMode>,
)
