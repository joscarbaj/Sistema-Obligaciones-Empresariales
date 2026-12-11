require('dotenv').config();
const nodemailer = require('nodemailer');

const transporter = nodemailer.createTransport({
    service: 'gmail',
    auth: {
        user: process.env.GMAIL_USER,
        pass: process.env.GMAIL_APP_PASSWORD
    }
});

async function enviarCorreo(asunto, mensaje) {
    const resultado = await transporter.sendMail({
        from: `"Grupo Empresarial JD" <${process.env.GMAIL_USER}>`,
        to: process.env.GMAIL_DESTINO,
        subject: asunto,
        html: mensaje
    });

    console.log('Correo enviado correctamente.');

    return resultado;
}

async function probarCorreo() {
    await enviarCorreo(
        'Prueba de notificaciones - Grupo Empresarial JD',
        `
        <h2>Grupo Empresarial JD</h2>
        <p>El sistema de notificaciones está funcionando.</p>
        <p>Recibirá avisos de las obligaciones próximas
        a vencer.</p>
        <hr>
        <p>Sistema de Gestión y Seguimiento - UNICAH</p>
        `
    );
}

module.exports = {
    enviarCorreo,
    probarCorreo
};