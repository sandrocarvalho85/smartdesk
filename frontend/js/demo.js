// In-memory demo only. All application data is discarded on refresh.
const demo = (() => {
  const people = ['Ana', 'Carlos', 'Bruno', 'Diana'];
  const samples = [
    ['Instalação do leitor de PDF','Preciso abrir documentos em PDF no computador do setor.',0,1,'Leitor instalado e testado.'],
    ['Conexão instável na sala 5','A rede cai durante as reuniões na sala 5.',2],
    ['Monitor sem sinal','O monitor externo deixou de exibir imagem.',0,3,'Cabo HDMI substituído e testado.'],
    ['Impressora do financeiro offline','A impressora não responde a trabalhos enviados pela equipe.',0,1,'Endereço IP corrigido e impressão de teste concluída.'],
    ['Teclado com falha','Algumas teclas deixaram de funcionar.',2,3],
    ['Atualização do pacote Office','Preciso da versão atualizada para abrir uma planilha.',0,1],
    ['Computador lento na inicialização','O computador demora mais de dez minutos para iniciar.',0],
    ['Acesso à pasta compartilhada','A pasta de relatórios está inacessível desde ontem.',0,3],
    ['VPN não conecta','A conexão com a VPN falha ao iniciar o expediente.',0],
    ['Falha na sincronização do e-mail','As mensagens novas não aparecem na caixa de entrada.',0]
  ];
  let tickets = [];
  let actor = 0;
  const technician = () => actor === 1;

  function add(title, desc, owner = actor, time = Date.now()) {
    const ticket = {id: 1001 + tickets.length, title, desc, owner, tech: null, events: [time]};
    tickets.unshift(ticket);
    return ticket;
  }

  function reset() {
    actor = 0;
    tickets = [];
    samples.forEach(([title, desc, owner, tech, solution], i) => {
      const time = Date.now() - ((samples.length - i - 1) * 370 + 12) * 60000;
      const ticket = add(title, desc, owner, time);
      if (tech != null) {
        ticket.tech = tech;
        ticket.events.push(time + 300000);
      }
      if (solution) {
        ticket.res = solution;
        ticket.events.push(time + 600000);
      }
    });
  }

  function list(mine = false) {
    return tickets.filter(t => technician() ? !mine || t.tech === actor : t.owner === actor);
  }

  function claim(ticket) {
    if (!technician() || ticket.tech !== null) return;
    ticket.tech = actor;
    ticket.events.push(Date.now());
  }

  function resolve(ticket, text) {
    if (!technician() || ticket.tech !== actor || ticket.res || text.length < 10) return;
    ticket.res = text;
    ticket.events.push(Date.now());
  }

  reset();
  return {
    people, list, reset, technician, claim, resolve,
    get actor() { return actor; },
    switchTo(id) { if ([0, 1].includes(id)) actor = id; },
    open(title, desc) { if (!technician()) return add(title, desc); }
  };
})();
