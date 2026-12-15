import { useState, useEffect, useMemo } from 'react'
import { getBooks, deleteBook } from '../../api/booksApi'
import { getAuthors } from '../../api/authorsApi'
import BookForm from './BookForm'

const COLUMNS = [
  { key: 'bookName', label: 'Title' },
  { key: 'publicationYear', label: 'Year' },
  { key: 'author', label: 'Author' },
  { key: 'remainingBooks', label: 'Available' },
]

function sortValue(book, key) {
  return key === 'author' ? book.authorDTO?.authorName ?? null : book[key] ?? null
}

export default function BookList({ apiType }) {
  const [books, setBooks] = useState([])
  const [authors, setAuthors] = useState([])
  const [editing, setEditing] = useState(null)
  const [showCreate, setShowCreate] = useState(false)
  const [error, setError] = useState('')
  const [sortKey, setSortKey] = useState(null)
  const [sortDir, setSortDir] = useState('asc')

  const toggleSort = key => {
    if (sortKey === key) {
      setSortDir(d => (d === 'asc' ? 'desc' : 'asc'))
    } else {
      setSortKey(key)
      setSortDir('asc')
    }
  }

  const sortedBooks = useMemo(() => {
    if (!sortKey) return books
    return [...books].sort((a, b) => {
      const va = sortValue(a, sortKey)
      const vb = sortValue(b, sortKey)
      if (va == null) return vb == null ? 0 : 1
      if (vb == null) return -1
      const cmp = typeof va === 'number' && typeof vb === 'number'
        ? va - vb
        : String(va).localeCompare(String(vb), undefined, { numeric: true })
      return sortDir === 'asc' ? cmp : -cmp
    })
  }, [books, sortKey, sortDir])

  const load = async () => {
    try {
      setError('')
      const [booksData, authorsData] = await Promise.all([getBooks(apiType), getAuthors(apiType)])
      setBooks(booksData)
      setAuthors(authorsData)
    } catch {
      setError('Failed to load books')
    }
  }

  useEffect(() => { load() }, [apiType])

  const handleDelete = async (id) => {
    if (!window.confirm('Delete this book?')) return
    try {
      await deleteBook(id, apiType)
      load()
    } catch (err) {
      setError(err.response?.data?.message || 'Delete failed')
    }
  }

  const handleSaved = () => {
    setEditing(null)
    setShowCreate(false)
    load()
  }

  const openCreate = () => {
    setEditing(null)
    setShowCreate(true)
  }

  const openEdit = (book) => {
    setShowCreate(false)
    setEditing(book)
  }

  return (
    <div className="bg-white rounded-lg shadow overflow-hidden">
      <div className="px-4 py-3 border-b flex justify-between items-center">
        <h2 className="font-semibold text-gray-800">Books</h2>
        <button
          onClick={openCreate}
          className="bg-blue-600 text-white px-3 py-1.5 rounded text-sm font-medium hover:bg-blue-700"
        >
          + New Book
        </button>
      </div>

      {(showCreate || editing) && (
        <div className="px-4 py-4 border-b bg-gray-50">
          <BookForm
            initial={editing}
            authors={authors}
            apiType={apiType}
            onSaved={handleSaved}
            onCancel={() => { setEditing(null); setShowCreate(false) }}
          />
        </div>
      )}

      {error && <p className="px-4 py-3 text-red-600 text-sm">{error}</p>}

      <table className="w-full text-sm">
        <thead className="bg-gray-50 text-gray-500 uppercase text-xs">
          <tr>
            {COLUMNS.map(col => (
              <th key={col.key} className="px-4 py-3 text-left">
                <button
                  type="button"
                  onClick={() => toggleSort(col.key)}
                  className="flex items-center gap-1 hover:text-gray-700"
                >
                  {col.label}
                  {sortKey === col.key && <span>{sortDir === 'asc' ? '▲' : '▼'}</span>}
                </button>
              </th>
            ))}
            <th className="px-4 py-3 text-left">Actions</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-gray-100">
          {sortedBooks.map(b => (
            <tr key={b.id} className="hover:bg-gray-50">
              <td className="px-4 py-3 font-medium text-gray-800">{b.bookName}</td>
              <td className="px-4 py-3 text-gray-600">{b.publicationYear}</td>
              <td className="px-4 py-3 text-gray-600">{b.authorDTO?.authorName}</td>
              <td className="px-4 py-3 text-gray-600">{b.remainingBooks ?? '—'}</td>
              <td className="px-4 py-3 space-x-3">
                <button
                  onClick={() => openEdit(b)}
                  className="text-blue-600 hover:underline text-sm"
                >
                  Edit
                </button>
                <button
                  onClick={() => handleDelete(b.id)}
                  className="text-red-600 hover:underline text-sm"
                >
                  Delete
                </button>
              </td>
            </tr>
          ))}
          {books.length === 0 && (
            <tr>
              <td colSpan={5} className="px-4 py-8 text-center text-gray-400">
                No books found
              </td>
            </tr>
          )}
        </tbody>
      </table>
    </div>
  )
}
