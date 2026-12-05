import React, { useState } from 'react';
import { 
  X, 
  LogIn, 
  UserPlus, 
  Mail, 
  Lock, 
  User, 
  AlertCircle, 
  CheckCircle2, 
  Building2
} from 'lucide-react';
import { api, guardarToken } from '../services/api';

export default function AuthModal({ isOpen, onClose, onAuthExitosa }) {
  const [esRegistro, setEsRegistro] = useState(false);
  const [correo, setCorreo] = useState('');
  const [clave, setClave] = useState('');
  const [nombres, setNombres] = useState('');
  const [apellidos, setApellidos] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState('');

  if (!isOpen) return null;

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setEnviando(true);
    try {
      const sesion = esRegistro
        ? await api.registro({ nombres, apellidos, correo, clave })
        : await api.login(correo, clave);
      guardarToken(sesion.token);
      setClave('');
      setCorreo('');
      setNombres('');
      setApellidos('');
      setEsRegistro(false);
      onAuthExitosa(sesion.usuario);
      onClose();
    } catch (err) {
      setError(err.message);
    } finally {
      setEnviando(false);
    }
  };

  return (
    <div className="modal-backdrop-blur" onClick={onClose}>
      <div className="modal-window-container modal-auth" onClick={e => e.stopPropagation()}>
        <div className="auth-header-banner">
          <div className="auth-brand-badge">
            <Building2 size={24} />
          </div>
          <h3 className="auth-title">
            {esRegistro ? 'Registro de Estudiante' : 'Acceso a la Plataforma'}
          </h3>
          <p className="auth-subtitle">
            {esRegistro 
              ? 'Crea tu cuenta institucional para reservar laboratorios y aulas.' 
              : 'Ingresa con tu correo institucional y contraseña.'}
          </p>
          <button className="btn-modal-close" onClick={onClose}>
            <X size={20} />
          </button>
        </div>

        {error && (
          <div className="modal-error-box">
            <AlertCircle size={18} />
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} className="auth-form-body">
          {esRegistro && (
            <>
              <div className="form-row-dual">
                <div className="form-group-field">
                  <label className="field-label">Nombres:</label>
                  <input 
                    type="text" 
                    placeholder="ej. María"
                    value={nombres}
                    onChange={e => setNombres(e.target.value)}
                    required
                    className="field-input"
                  />
                </div>
                <div className="form-group-field">
                  <label className="field-label">Apellidos:</label>
                  <input 
                    type="text" 
                    placeholder="ej. Fernández"
                    value={apellidos}
                    onChange={e => setApellidos(e.target.value)}
                    required
                    className="field-input"
                  />
                </div>
              </div>
            </>
          )}

          <div className="form-group-field">
            <label className="field-label">Correo Institucional:</label>
            <div className="input-with-icon">
              <Mail size={16} className="input-icon" />
              <input 
                type="email" 
                placeholder="usuario@universidad.edu.pe"
                value={correo}
                onChange={e => setCorreo(e.target.value)}
                required
                className="field-input input-padded"
              />
            </div>
          </div>

          <div className="form-group-field">
            <label className="field-label">Contraseña (mínimo 8 caracteres):</label>
            <div className="input-with-icon">
              <Lock size={16} className="input-icon" />
              <input 
                type="password" 
                placeholder="••••••••"
                value={clave}
                onChange={e => setClave(e.target.value)}
                required
                minLength={8}
                className="field-input input-padded"
              />
            </div>
          </div>

          <button type="submit" className="btn-auth-submit" disabled={enviando}>
            {esRegistro ? 'Completar Registro' : 'Iniciar Sesión'}
          </button>
        </form>

        <div className="auth-footer-toggle">
          {esRegistro ? (
            <span>
              ¿Ya tienes una cuenta?{' '}
              <button 
                type="button" 
                className="link-toggle"
                onClick={() => { setEsRegistro(false); setError(''); }}
              >
                Inicia sesión aquí
              </button>
            </span>
          ) : (
            <span>
              ¿Eres nuevo estudiante?{' '}
              <button 
                type="button" 
                className="link-toggle"
                onClick={() => { setEsRegistro(true); setError(''); }}
              >
                Regístrate gratis
              </button>
            </span>
          )}
        </div>
      </div>
    </div>
  );
}
