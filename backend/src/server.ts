import { buildApp } from './app.js';

async function main() {
  const bundle = await buildApp();
  const { url } = await bundle.start();
  console.log(`🚀 تحدّي العقول Backend listening on ${url}`);

  const shutdown = async () => {
    console.log('Shutting down gracefully...');
    await bundle.close();
    process.exit(0);
  };

  process.on('SIGINT', shutdown);
  process.on('SIGTERM', shutdown);
}

main().catch((err) => {
  console.error('Fatal startup error:', err);
  process.exit(1);
});
