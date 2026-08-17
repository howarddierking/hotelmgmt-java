import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { RegistrationPage } from './features/registration/RegistrationPage'
import './styles.css'

const container = document.getElementById('root')
if (!container) {
  throw new Error('Missing #root element')
}

createRoot(container).render(
  <StrictMode>
    <RegistrationPage />
  </StrictMode>,
)
