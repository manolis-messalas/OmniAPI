import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import AuthorList from '../components/authors/AuthorList'
import BookList from '../components/books/BookList'
import { ApiType, loadStoredApiType, storeApiType } from '../api/apiConfig'

export default function AdminPage() {
  const [activeTab, setActiveTab] = useState('authors')
  const [apiType, setApiType] = useState(loadStoredApiType)

  const handleApiTypeClick = type => {
    if (!type.implemented) {
      // TODO: implement WebSockets (roadmap 0c), GraphQL (0d) and gRPC (0e); no-op until then
      return
    }
    setApiType(type.value)
    storeApiType(type.value)
  }
  const { logout } = useAuth()
  const navigate = useNavigate()

  const handleLogout = () => {
    logout()
    navigate('/login')
  }

  return (
    <div className="min-h-screen bg-gray-100">
      <header className="bg-white shadow-sm">
        <div className="max-w-6xl mx-auto px-4 py-4 flex justify-between items-center">
          <h1 className="text-xl font-bold text-gray-800">OmniAPI Admin</h1>
          <button
            onClick={handleLogout}
            className="text-sm text-gray-600 hover:text-gray-900"
          >
            Sign Out
          </button>
        </div>
      </header>

      <main className="max-w-6xl mx-auto px-4 py-6">
        <div className="flex flex-wrap items-center gap-2 mb-4">
          <span className="text-sm font-medium text-gray-600">API type:</span>
          {Object.values(ApiType).map(type => (
            <button
              key={type.value}
              onClick={() => handleApiTypeClick(type)}
              aria-pressed={apiType === type.value}
              className={`px-3 py-1.5 rounded text-sm font-medium ${
                apiType === type.value
                  ? 'bg-blue-600 text-white'
                  : type.implemented
                    ? 'bg-white text-gray-700 hover:bg-gray-50 border border-gray-200'
                    : 'bg-gray-100 text-gray-400 border border-gray-200 cursor-not-allowed'
              }`}
            >
              {type.label}
            </button>
          ))}
        </div>

        <div className="flex space-x-1 mb-6">
          {['authors', 'books'].map(tab => (
            <button
              key={tab}
              onClick={() => setActiveTab(tab)}
              className={`px-4 py-2 rounded font-medium text-sm capitalize ${
                activeTab === tab
                  ? 'bg-blue-600 text-white'
                  : 'bg-white text-gray-700 hover:bg-gray-50 border border-gray-200'
              }`}
            >
              {tab}
            </button>
          ))}
        </div>

        {activeTab === 'authors' && <AuthorList apiType={apiType} />}
        {activeTab === 'books' && <BookList apiType={apiType} />}
      </main>
    </div>
  )
}
