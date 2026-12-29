/** Cliente STOMP simulado: la prueba decide cuándo conecta, qué recibe y cuándo se corta. */
interface Config {
  connectHeaders: Record<string, string>;
  beforeConnect?: () => void;
  onConnect?: () => void;
  onDisconnect?: () => void;
  onStompError?: () => void;
  onWebSocketClose?: () => void;
}

export class FakeClient {
  static ultimo: FakeClient | null = null;

  connected = false;
  activo = false;
  connectHeaders: Record<string, string>;
  publicados: Array<{ destination: string; body: string }> = [];
  private suscripciones = new Map<string, (message: { body: string }) => void>();

  constructor(readonly config: Config) {
    this.connectHeaders = config.connectHeaders;
    FakeClient.ultimo = this;
  }

  activate() {
    this.activo = true;
  }

  deactivate() {
    this.activo = false;
    this.connected = false;
  }

  subscribe(destino: string, callback: (message: { body: string }) => void) {
    this.suscripciones.set(destino, callback);
  }

  publish(mensaje: { destination: string; body: string }) {
    this.publicados.push(mensaje);
  }

  conectar() {
    this.config.beforeConnect?.();
    this.connected = true;
    this.config.onConnect?.();
  }

  cortar() {
    this.connected = false;
    this.config.onWebSocketClose?.();
  }

  recibir(destino: string, body: string) {
    const callback = this.suscripciones.get(destino);
    if (!callback) throw new Error(`Nadie está suscrito a ${destino}`);
    callback({ body });
  }
}
