const paths = {
  file: 'M6 4h4V3a3 3 0 0 1 3-3h7a3 3 0 0 1 3 3v15q0 3-3 3h-1q0 3-3 3H6q-3 0-3-3H1v-8h2V7zm2 1L4 9v6h11a2 2 0 0 1 2 2v2a2 2 0 0 1-2 2H4q0 2 2 2h10q2 0 2-2V7q0-2-2-2zM7 9h2v4H7zm3 0h2v4h-2zm3 0h2v4h-2zm-6 8h1v2H7zm2 0h2v2H9zm3 0h2v2h-2z',
  vocals: 'M8 3q2 2 3 2v3L9 6v5a2.5 2 0 1 1-2-2V4zM13 8a5 5 0 0 1 7 7zm-1 0 7 8-11 7-1-1-1 1-1-1 1-1-1-1zm1 6-2 2q-1 2 1 1l2-2q1-2-1-1',
  drums: 'M2 8q0-3 2-2c-4 7 20 7 16 0q2-1 2 2v9c0 6-20 6-20 0zM3 3l2 1q7-2 14 0l2-1q2 0 0 2l-7 4q-2 0-1-1l4-3q-5-1-10 0l4 3q1 1-1 1L3 5q-2-2 0-2',
  bass: 'M17 5l1-1 1 1-1-2 1-1 1 1V2l2-1 1 1-1 2-2 1v2zM16 6l1 1L2 22l-1-1zm2 2L4 23l-1-1L17 8zM1 19C0 13 6 16 6 12q0-4 3-4l-1 4zm4 4 7-7q3 0 4-2 0 3-4 4-2 6-7 5',
  other: 'M12 1c3 2 5 2 9 2v6c-3 0-5 0-8-2v10a5.3 5.3 0 1 1-2-4V2z',
  guitar: 'M19 4q0-2 3-3 2-1 1 1l-2 3zM18 5l1 1-9 10-2-2zM10 7C5 10 8 12 3 14c-6 2 3 13 6 7 1-4 5-2 6-7-2 3-3 1-5 4l-4-4c3-4 2-2 4-7zm-3 8 1-1 3 3-1 1z',
  piano: 'M2 0h20q2 0 2 2v20q0 2-2 2H2q-2 0-2-2V2q0-2 2-2zm0 2v20h3v-9H4V2zm5 11v9h4v-9h-1V2H9v11zm6 0v9h4v-9h-2V2h-1v11zm6 0v9h3V2h-2v11z',
  speaker: 'M4 8h3l5-4q3-2 3 2v12q0 4-3 2l-5-4H4q-2 0-2-2v-4q0-2 2-2m13 0q4 4 0 8l-1-2q2-2 0-4z',
  muted: 'M4 8h3l5-4q3-2 3 2v12q0 4-3 2l-5-4H4q-2 0-2-2v-4q0-2 2-2m15 1 2 2 2-2 1 1-2 2 2 2-1 1-2-2-2 2-1-1 2-2-2-2z',
  volume: 'M1 11h2v3H1zm3-3h2v9H4zm3-5h2v18H7zm3 3h2v12h-2zm4 2h2v8h-2zm3-3h2v14h-2zm3 6h2v3h-2z',
  play: 'M4.8 3.2c0-2 2.2-3.3 4-2.2l14 8.3c1.7 1 1.7 3.7 0 4.7l-14 8.3c-1.8 1-4-.2-4-2.3z',
  pause: 'M4 3q0-1.5 1.5-1.5H9q1.5 0 1.5 1.5v18q0 1.5-1.5 1.5H5.5Q4 22.5 4 21zm9.5 0q0-1.5 1.5-1.5h3.5Q20 1.5 20 3v18q0 1.5-1.5 1.5H15q-1.5 0-1.5-1.5z',
  skip: 'M2.5 3q0-1 1-1h2q1 0 1 1v18q0 1-1 1h-2q-1 0-1-1zm17-1q2-1 2 1v18q0 2-2 1l-11-9q-1-1 0-2z',
  loop: 'M15 3l5 3-5 3V7H8q-5 0-4 6l-2 1Q0 5 8 5h7zM9 21l-5-3 5-3v2h7q5 0 4-6l2-1q2 9-6 9H9z',
  reset: 'M12 5V2L8 6l4 4V7a5 5 0 1 1-4.9 6H5.08A7 7 0 1 0 12 5z',
  bolt: 'M13 0h2l-1 9h5L8 24H7l2-10H5z',
  menu: 'M1 4h22v1.5H1zm0 7h22v1.5H1zm0 7h22v1.5H1z',
}

export default function PlayerIcon({ name, size = 24 }: { name: keyof typeof paths; size?: number }) {
  return (
    <svg aria-hidden="true" width={size} height={size} viewBox="0 0 24 24" fill="currentColor">
      <path d={paths[name]} fillRule="evenodd" />
    </svg>
  )
}
