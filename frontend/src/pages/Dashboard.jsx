import { useState, useEffect } from 'react';
import { API_URL } from '../config';
import { authFetch } from '../utils/auth';
import {
  AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip as RechartsTooltip, ResponsiveContainer, Legend,
  BarChart, Bar, LabelList
} from 'recharts';

const formatoMoneda = (valor) =>
  `$${Number(valor || 0).toLocaleString('es-MX', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;

export default function Dashboard() {
  const [ventas, setVentas] = useState([]);
  const [detalles, setDetalles] = useState([]);
  const [productos, setProductos] = useState([]);
  const [lotes, setLotes] = useState([]);
  const [loading, setLoading] = useState(true);
  const [errorCarga, setErrorCarga] = useState('');

  useEffect(() => {
    cargarDatosBI();
  }, []);

  const cargarDatosBI = async () => {
    setLoading(true);
    setErrorCarga('');
    try {
      const [ventasRes, detallesRes, prodRes, lotesRes] = await Promise.all([
        authFetch(`${API_URL}/api/ventas`),
        authFetch(`${API_URL}/api/ventas/detalles`),
        authFetch(`${API_URL}/api/productos?page=0&size=1000`),
        authFetch(`${API_URL}/api/lotes`)
      ]);

      if (!ventasRes.ok || !detallesRes.ok || !prodRes.ok) {
        throw new Error('No se pudieron cargar las métricas financieras.');
      }

      setVentas(await ventasRes.json());
      setDetalles(await detallesRes.json());
      const prodData = await prodRes.json();
      setProductos(prodData.content || prodData);
      setLotes(lotesRes.ok ? await lotesRes.json() : []);
    } catch (err) {
      console.error('Error al cargar datos para BI:', err);
      setErrorCarga(err.message || 'Error de conexión al cargar métricas.');
    } finally {
      setLoading(false);
    }
  };

  const hace30Dias = new Date();
  hace30Dias.setDate(hace30Dias.getDate() - 30);

  const ventasMes = ventas.filter(v => new Date(v.fechaVenta) >= hace30Dias);
  const idsVentasMes = new Set(ventasMes.map(v => v.idVenta));
  const detallesMes = detalles.filter(d => d.venta && idsVentasMes.has(d.venta.idVenta));

  const ingresosBrutos = ventasMes.reduce((sum, v) => sum + Number(v.totalVenta || 0), 0);
  const ticketPromedio = ventasMes.length > 0 ? ingresosBrutos / ventasMes.length : 0;

  const costoTotalMercancia = detallesMes.reduce(
    (sum, d) => sum + Number(d.precioCompraHistorico || 0) * Number(d.cantidad || 0),
    0
  );
  const utilidadNeta = ingresosBrutos - costoTotalMercancia;

  const valorInventario = productos.reduce(
    (sum, p) => sum + Number(p.stockTotal || 0) * Number(p.precioVentaAct || 0),
    0
  );
  const capitalEnLotes = lotes.reduce(
    (sum, l) => sum + Number(l.cantidadDisponible || 0) * Number(l.precioCompra || 0),
    0
  );

  const costoPorVenta = {};
  detallesMes.forEach(d => {
    const idVenta = d.venta.idVenta;
    costoPorVenta[idVenta] = (costoPorVenta[idVenta] || 0) + Number(d.precioCompraHistorico || 0) * Number(d.cantidad || 0);
  });

  const ventasPorDia = {};
  ventasMes.forEach(v => {
    const f = new Date(v.fechaVenta);
    const iso = `${f.getFullYear()}-${String(f.getMonth() + 1).padStart(2, '0')}-${String(f.getDate()).padStart(2, '0')}`;
    const fechaStr = f.toLocaleDateString('es-MX', { month: 'short', day: 'numeric' });
    if (!ventasPorDia[iso]) {
      ventasPorDia[iso] = { iso, fecha: fechaStr, ingresos: 0, ganancia: 0 };
    }
    const total = Number(v.totalVenta || 0);
    ventasPorDia[iso].ingresos += total;
    ventasPorDia[iso].ganancia += total - (costoPorVenta[v.idVenta] || 0);
  });
  const dataGraficaTendencia = Object.values(ventasPorDia).sort((a, b) => a.iso.localeCompare(b.iso));

  const ventasPorProducto = {};
  detallesMes.forEach(d => {
    const nombre = d.producto?.nombre || 'Producto';
    if (!ventasPorProducto[nombre]) {
      ventasPorProducto[nombre] = { nombre, cantidad: 0 };
    }
    ventasPorProducto[nombre].cantidad += Number(d.cantidad || 0);
  });
  const dataTopProductos = Object.values(ventasPorProducto)
    .sort((a, b) => b.cantidad - a.cantidad)
    .slice(0, 5);

  const alertasStock = productos
    .filter(p => Number(p.stockTotal || 0) <= 5)
    .sort((a, b) => Number(a.stockTotal || 0) - Number(b.stockTotal || 0));

  if (loading) {
    return <div style={{ color: 'var(--text-muted)', textAlign: 'center', marginTop: '50px' }}>Analizando finanzas y procesando reportes...</div>;
  }

  const KpiCard = ({ titulo, valor, subtitulo, colorBorde }) => (
    <div style={{ flex: 1, backgroundColor: 'var(--bg-panel)', padding: '24px', borderRadius: '12px', border: '1px solid var(--border-color)', borderBottom: `4px solid ${colorBorde}`, minWidth: '200px' }}>
      <p style={{ margin: '0 0 8px 0', color: 'var(--text-muted)', fontSize: '0.85rem', textTransform: 'uppercase', letterSpacing: '1px', fontWeight: '600' }}>{titulo}</p>
      <h2 style={{ margin: 0, color: 'var(--text-main)', fontSize: '2rem' }}>{valor}</h2>
      <p style={{ margin: '8px 0 0 0', color: 'var(--text-muted)', fontSize: '0.8rem' }}>{subtitulo}</p>
    </div>
  );

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '32px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 style={{ margin: 0, color: 'var(--text-main)', fontSize: '1.8rem', fontWeight: '600' }}>Business Intelligence</h1>
          <p style={{ margin: '4px 0 0 0', color: 'var(--text-muted)', fontSize: '0.95rem' }}>Análisis financiero de los últimos 30 días</p>
        </div>
        <button onClick={cargarDatosBI} style={{ padding: '10px 16px', backgroundColor: 'var(--bg-panel)', color: 'var(--text-main)', border: '1px solid var(--border-color)', borderRadius: '6px', cursor: 'pointer', fontWeight: '500' }}>
          ↻ Actualizar Métricas
        </button>
      </div>

      {errorCarga && (
        <div style={{ backgroundColor: 'rgba(229, 62, 62, 0.08)', color: '#C53030', border: '1px solid #FEB2B2', padding: '12px 16px', borderRadius: '8px', fontSize: '0.9rem' }}>
          {errorCarga}
        </div>
      )}

      <div style={{ display: 'flex', gap: '24px', flexWrap: 'wrap' }}>
        <KpiCard
          titulo="Ingresos Brutos"
          valor={formatoMoneda(ingresosBrutos)}
          subtitulo={`${ventasMes.length} ${ventasMes.length === 1 ? 'ticket emitido' : 'tickets emitidos'}`}
          colorBorde="#47bfff"
        />
        <KpiCard
          titulo="Utilidad Neta"
          valor={formatoMoneda(utilidadNeta)}
          subtitulo="Ganancia real tras costo PEPS de mercancía"
          colorBorde="#3ECF8E"
        />
        <KpiCard
          titulo="Ticket Promedio"
          valor={formatoMoneda(ticketPromedio)}
          subtitulo="Gasto promedio por cliente"
          colorBorde="#F25623"
        />
        <KpiCard
          titulo="Valor de Inventario"
          valor={formatoMoneda(valorInventario)}
          subtitulo={lotes.length > 0 ? `Capital en lotes (costo): ${formatoMoneda(capitalEnLotes)}` : 'Valor estimado a precio de venta'}
          colorBorde="#9b59b6"
        />
      </div>

      <div style={{ display: 'flex', gap: '24px', flexWrap: 'wrap' }}>
        <div style={{ flex: '2', minWidth: 'min(100%, 340px)', backgroundColor: 'var(--bg-panel)', padding: '24px', borderRadius: '12px', border: '1px solid var(--border-color)' }}>
          <h3 style={{ margin: '0 0 24px 0', color: 'var(--text-main)', fontSize: '1.1rem' }}>Flujo de Caja vs Ganancia Neta</h3>
          {dataGraficaTendencia.length === 0 ? (
            <div style={{ height: '300px', display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--text-muted)' }}>
              Aún no hay ventas en los últimos 30 días.
            </div>
          ) : (
            <div style={{ width: '100%', height: '300px' }}>
              <ResponsiveContainer>
                <AreaChart data={dataGraficaTendencia} margin={{ top: 10, right: 16, left: 0, bottom: 0 }}>
                  <defs>
                    <linearGradient id="colorIngreso" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="5%" stopColor="#0284C7" stopOpacity={0.25} />
                      <stop offset="95%" stopColor="#0284C7" stopOpacity={0} />
                    </linearGradient>
                    <linearGradient id="colorGanancia" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="5%" stopColor="#10B981" stopOpacity={0.25} />
                      <stop offset="95%" stopColor="#10B981" stopOpacity={0} />
                    </linearGradient>
                  </defs>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" vertical={false} />
                  <XAxis dataKey="fecha" stroke="#4A5568" tick={{ fill: '#4A5568', fontSize: 12 }} tickLine={false} axisLine={false} />
                  <YAxis stroke="#4A5568" tick={{ fill: '#4A5568', fontSize: 12 }} tickLine={false} axisLine={false} tickFormatter={(value) => `$${Number(value).toLocaleString('es-MX')}`} />
                  <RechartsTooltip
                    contentStyle={{ backgroundColor: '#FFFFFF', borderColor: '#E2E8F0', color: '#2D3748', borderRadius: '8px', boxShadow: '0 4px 12px rgba(0,0,0,0.08)' }}
                    itemStyle={{ color: '#2D3748' }}
                    formatter={(value) => [formatoMoneda(value), undefined]}
                  />
                  <Legend verticalAlign="top" height={36} wrapperStyle={{ fontSize: '0.9rem', color: '#2D3748' }} />
                  <Area type="monotone" name="Ingresos Brutos" dataKey="ingresos" stroke="#0284C7" strokeWidth={3} fillOpacity={1} fill="url(#colorIngreso)" dot={{ r: 4, strokeWidth: 2, fill: '#FFFFFF' }} activeDot={{ r: 6 }} />
                  <Area type="monotone" name="Ganancia Neta" dataKey="ganancia" stroke="#10B981" strokeWidth={3} fillOpacity={1} fill="url(#colorGanancia)" dot={{ r: 4, strokeWidth: 2, fill: '#FFFFFF' }} activeDot={{ r: 6 }} />
                </AreaChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>

        <div style={{ flex: '1', minWidth: 'min(100%, 280px)', backgroundColor: 'var(--bg-panel)', padding: '24px', borderRadius: '12px', border: '1px solid var(--border-color)' }}>
          <h3 style={{ margin: '0 0 24px 0', color: 'var(--text-main)', fontSize: '1.1rem' }}>Artículos Más Vendidos</h3>
          {dataTopProductos.length === 0 ? (
            <div style={{ height: '300px', display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--text-muted)' }}>
              Sin artículos vendidos aún.
            </div>
          ) : (
            <div style={{ width: '100%', height: '300px' }}>
              <ResponsiveContainer>
                <BarChart data={dataTopProductos} layout="vertical" margin={{ top: 0, right: 56, left: 8, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" horizontal={false} />
                  <XAxis type="number" hide />
                  <YAxis dataKey="nombre" type="category" tick={{ fill: '#2D3748', fontSize: 12 }} tickLine={false} axisLine={false} width={145} />
                  <RechartsTooltip
                    cursor={{ fill: 'rgba(43, 76, 126, 0.06)' }}
                    contentStyle={{ backgroundColor: '#FFFFFF', borderColor: '#E2E8F0', color: '#2D3748', borderRadius: '8px', boxShadow: '0 4px 12px rgba(0,0,0,0.08)' }}
                    formatter={(value) => [`${value} unidades`, 'Cantidad Vendida']}
                  />
                  <Bar name="Cantidad Vendida" dataKey="cantidad" fill="#F25623" radius={[0, 4, 4, 0]} barSize={24}>
                    <LabelList dataKey="cantidad" position="right" fill="#2D3748" fontSize={12} fontWeight="bold" formatter={(val) => `${val} und`} />
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>
      </div>

      <div style={{ backgroundColor: 'var(--bg-panel)', padding: '24px', borderRadius: '12px', border: '1px solid var(--border-color)' }}>
        <h3 style={{ margin: '0 0 16px 0', color: 'var(--text-main)', fontSize: '1.1rem', display: 'flex', alignItems: 'center', gap: '8px' }}>
          <span style={{ color: '#E53E3E' }}>⚠️</span> Alertas de Reabastecimiento Crítico
        </h3>

        {alertasStock.length === 0 ? (
          <p style={{ color: '#059669', margin: 0 }}>Todo el inventario cuenta con stock saludable.</p>
        ) : (
          <div style={{ overflowX: 'auto' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border-color)' }}>
                  <th style={{ padding: '12px 0', color: 'var(--text-muted)', fontSize: '0.85rem' }}>SKU</th>
                  <th style={{ padding: '12px 0', color: 'var(--text-muted)', fontSize: '0.85rem' }}>Producto</th>
                  <th style={{ padding: '12px 0', color: 'var(--text-muted)', fontSize: '0.85rem' }}>Stock Actual</th>
                  <th style={{ padding: '12px 0', color: 'var(--text-muted)', fontSize: '0.85rem', textAlign: 'right' }}>Acción Recomendada</th>
                </tr>
              </thead>
              <tbody>
                {alertasStock.map(p => {
                  const stockNum = Number(p.stockTotal || 0);
                  return (
                    <tr key={p.idProducto} style={{ borderBottom: '1px dashed var(--border-color)' }}>
                      <td style={{ padding: '12px 0', color: 'var(--text-muted)' }}>#{p.idProducto.toString().padStart(4, '0')}</td>
                      <td style={{ padding: '12px 0', color: 'var(--text-main)' }}>{p.nombre}</td>
                      <td style={{ padding: '12px 0' }}>
                        <span style={{ backgroundColor: stockNum === 0 ? 'rgba(229, 62, 62, 0.1)' : 'rgba(217, 119, 6, 0.12)', color: stockNum === 0 ? '#C53030' : '#B45309', padding: '4px 8px', borderRadius: '4px', fontWeight: 'bold', fontSize: '0.85rem' }}>
                          {stockNum} {stockNum === 1 ? 'unidad' : 'unidades'}
                        </span>
                      </td>
                      <td style={{ padding: '12px 0', textAlign: 'right', color: 'var(--text-muted)', fontSize: '0.9rem' }}>
                        Contactar proveedor
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
