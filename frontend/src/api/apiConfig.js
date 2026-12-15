/**
 * Runtime API configuration for OmniAPI.
 *
 * The admin UI can talk to the backend through several API types. Every call in
 * booksApi.js / authorsApi.js accepts an `apiType` string; this module is the
 * single source of truth that maps that string to concrete endpoints, headers
 * and protocol behaviour.
 *
 * `ApiType` is the only list of API types. REST and SOAP are implemented;
 * WebSockets, GraphQL and gRPC are listed so the UI can show them, but have no
 * endpoint config yet (roadmap Tier 0c-0e) and resolve to REST if used.
 *
 * SOAP note: the backend (Spring-WS) is a SOAP 1.1 service, so SOAP requests use
 * the SOAP 1.1 envelope namespace and a `text/xml` content type. The backend
 * schema uses elementFormDefault="qualified", so request children are emitted
 * with the `gs:` namespace prefix.
 */

/** Base path of the REST controllers. */
export const REST_BASE = '/api/rest'

/** Single SOAP endpoint that serves every operation. */
export const SOAP_BASE = '/api/ws'

/** Target namespace shared by every request/response element in the WSDL. */
export const SOAP_NAMESPACE = 'http://spring.io/guides/gs-producing-web-service'

/** SOAP 1.1 envelope namespace expected by Spring-WS. */
export const SOAP_ENVELOPE_NAMESPACE = 'http://schemas.xmlsoap.org/soap/envelope/'

/** The supported API types: the only list of API types in the frontend. */
export const ApiType = Object.freeze({
  REST: Object.freeze({ value: 'rest-default', label: 'REST', implemented: true }),
  SOAP: Object.freeze({ value: 'soap', label: 'SOAP', implemented: true }),
  WEBSOCKETS: Object.freeze({ value: 'websockets', label: 'WebSockets', implemented: false }),
  GRAPHQL: Object.freeze({ value: 'graphql', label: 'GraphQL', implemented: false }),
  GRPC: Object.freeze({ value: 'grpc', label: 'gRPC', implemented: false }),
})

/** Fallback used whenever an apiType is missing or not recognised. */
export const DEFAULT_API_TYPE = ApiType.REST.value

/** localStorage key for the selected API type. */
const STORAGE_KEY = 'omniapi.apiType'

/** @returns {boolean} true when `value` is an implemented API type. */
function isImplemented(value) {
  return Object.values(ApiType).some(t => t.value === value && t.implemented)
}

/**
 * Read the stored API type; unknown, unimplemented or missing values (or
 * unavailable storage) fall back to REST.
 * @returns {string}
 */
export function loadStoredApiType() {
  try {
    const stored = localStorage.getItem(STORAGE_KEY)
    return isImplemented(stored) ? stored : DEFAULT_API_TYPE
  } catch {
    return DEFAULT_API_TYPE
  }
}

/** Persist the selected API type; storage failures are ignored. */
export function storeApiType(value) {
  try {
    localStorage.setItem(STORAGE_KEY, value)
  } catch {
    // storage unavailable (private mode, blocked site data): selection just won't persist
  }
}

/**
 * Logical resource keys used by the API modules. Each maps to a concrete URL
 * per API type via the `endpoints` object on the config.
 */
const REST_ENDPOINTS = {
  books: `${REST_BASE}/books`,
  bookById: `${REST_BASE}/book`, // append /{name}
  createBook: `${REST_BASE}/addBook`,
  updateBook: `${REST_BASE}/books`, // append /{id}
  deleteBook: `${REST_BASE}/books`, // append /{id}
  addBookAuthor: `${REST_BASE}/addBookAuthor`,
  authors: `${REST_BASE}/authors`,
  authorById: `${REST_BASE}/author`, // append /{id}
  createAuthor: `${REST_BASE}/createAuthor`,
  updateAuthor: `${REST_BASE}/authors`, // append /{id}
  deleteAuthor: `${REST_BASE}/authors`, // append /{id}
}

/** SOAP routes every resource through the single SOAP endpoint. */
const SOAP_ENDPOINTS = Object.fromEntries(
  Object.keys(REST_ENDPOINTS).map(key => [key, SOAP_BASE])
)

const REST_HEADERS = { 'Content-Type': 'application/json', Accept: 'application/json' }
const SOAP_HEADERS = { 'Content-Type': 'text/xml; charset=utf-8', Accept: 'text/xml', SOAPAction: '' }

/** Endpoint configs; only implemented API types appear here. */
const CONFIGS = {
  [ApiType.REST.value]: { primaryProtocol: 'rest', endpoints: REST_ENDPOINTS },
  [ApiType.SOAP.value]: { primaryProtocol: 'soap', endpoints: SOAP_ENDPOINTS },
}

/**
 * Resolve the config for an API type, falling back to the default for unknown,
 * unimplemented or missing values.
 * @param {string} [apiType]
 * @returns {object} the config object
 */
export function getApiConfig(apiType) {
  return CONFIGS[apiType] || CONFIGS[DEFAULT_API_TYPE]
}

/**
 * Resolve the URL for a logical resource under a given API type.
 * @param {string} apiType
 * @param {string} resource  one of the keys in REST_ENDPOINTS
 * @returns {string} the endpoint URL (full path from the site root)
 */
export function getApiEndpoint(apiType, resource) {
  const config = getApiConfig(apiType)
  return config.endpoints[resource] ?? REST_ENDPOINTS[resource]
}

/** @returns {boolean} true when the endpoint is the SOAP endpoint. */
export function isSoapEndpoint(endpoint) {
  return endpoint === SOAP_BASE
}

/**
 * Resolve the headers to send for an API type. When a `resource` is provided,
 * the protocol is decided from that resource's endpoint; otherwise the type's
 * primary protocol is used.
 * @param {string} apiType
 * @param {string} [resource]
 * @returns {Record<string,string>}
 */
export function getApiHeaders(apiType, resource) {
  const config = getApiConfig(apiType)
  const soap = resource
    ? isSoapEndpoint(config.endpoints[resource] ?? '')
    : config.primaryProtocol === 'soap'
  return { ...(soap ? SOAP_HEADERS : REST_HEADERS) }
}

// ---------------------------------------------------------------------------
// SOAP helpers (pure — no network). Shared by booksApi.js and authorsApi.js.
// ---------------------------------------------------------------------------

/**
 * Escape a value for safe inclusion as XML text content.
 * @param {*} value
 * @returns {string}
 */
export function escapeXml(value) {
  if (value === null || value === undefined) return ''
  return String(value)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;')
}

/**
 * Wrap an inner request fragment in a SOAP 1.1 envelope. The `gs` prefix is
 * bound to the backend's target namespace so callers can write `<gs:...>`.
 * @param {string} innerXml  the request element(s) for the SOAP Body
 * @returns {string} a complete SOAP envelope
 */
export function buildSoapEnvelope(innerXml) {
  return (
    '<?xml version="1.0" encoding="UTF-8"?>' +
    `<soapenv:Envelope xmlns:soapenv="${SOAP_ENVELOPE_NAMESPACE}" xmlns:gs="${SOAP_NAMESPACE}">` +
    '<soapenv:Header/>' +
    `<soapenv:Body>${innerXml}</soapenv:Body>` +
    '</soapenv:Envelope>'
  )
}

/**
 * Build an Error carrying a `response.data.message` shape so that UI components
 * (which read `err.response?.data?.message`) display SOAP fault text the same
 * way they display REST error bodies.
 * @param {string} message
 * @returns {Error}
 */
export function makeApiError(message) {
  const err = new Error(message)
  err.response = { data: { message } }
  return err
}

/**
 * Read the text content of the first descendant with the given local name,
 * regardless of namespace.
 * @param {Element|Document|null|undefined} parent
 * @param {string} localName
 * @returns {string|undefined}
 */
export function getElementText(parent, localName) {
  if (!parent) return undefined
  const el = parent.getElementsByTagNameNS('*', localName)[0]
  return el ? el.textContent : undefined
}

/**
 * Parse a string into a number, or undefined when not parseable.
 * @param {string|undefined} value
 * @returns {number|undefined}
 */
export function toNumber(value) {
  if (value === undefined || value === null || value === '') return undefined
  const n = Number(value)
  return Number.isNaN(n) ? undefined : n
}

/**
 * Parse a raw SOAP response body into an XML Document, throwing a meaningful
 * error on SOAP faults or malformed XML. Degrades gracefully if DOMParser is
 * not available in the host environment.
 * @param {string} xmlText  the raw response body
 * @returns {Document}
 */
export function parseSoapResponse(xmlText) {
  if (typeof DOMParser === 'undefined') {
    throw makeApiError('Cannot parse SOAP response: DOMParser is not available in this environment')
  }
  let doc
  try {
    doc = new DOMParser().parseFromString(xmlText ?? '', 'text/xml')
  } catch {
    throw makeApiError('Failed to parse SOAP response XML')
  }
  // Browsers report malformed XML via a <parsererror> element rather than throwing.
  if (doc.getElementsByTagName('parsererror').length > 0) {
    throw makeApiError('Malformed SOAP response XML')
  }
  const fault = extractSoapFault(doc)
  if (fault) {
    throw makeApiError(fault)
  }
  return doc
}

/**
 * Extract a human-readable fault message from a SOAP response, supporting both
 * SOAP 1.1 (`<faultstring>`) and SOAP 1.2 (`<Reason><Text>`) shapes.
 * @param {Document} doc
 * @returns {string|null} the fault text, or null when there is no fault
 */
function extractSoapFault(doc) {
  const faults = doc.getElementsByTagNameNS('*', 'Fault')
  if (faults.length === 0) return null
  const fault = faults[0]
  const message =
    getElementText(fault, 'faultstring') || // SOAP 1.1
    getElementText(fault, 'Text') ||         // SOAP 1.2 Reason/Text
    getElementText(fault, 'faultcode') ||
    'SOAP request failed'
  return message
}
